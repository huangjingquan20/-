package com.xinqing.ai.chat.controller;

import com.xinqing.ai.chat.dto.ChatRegenerateRequest;
import com.xinqing.ai.chat.dto.ChatStreamRequest;
import com.xinqing.ai.chat.dto.ConversationMessageResponse;
import com.xinqing.ai.chat.dto.PinConversationRequest;
import com.xinqing.ai.chat.dto.RenameConversationRequest;
import com.xinqing.ai.chat.mapper.ChatMapper;
import com.xinqing.ai.chat.service.ChatService;
import com.xinqing.ai.common.ApiResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

  private static final Logger log = LoggerFactory.getLogger(ChatController.class);
  private static final long SSE_TIMEOUT = 300_000L;

  private final ChatService chatService;

  public ChatController(ChatService chatService) {
    this.chatService = chatService;
  }

  /**
   * 流式对话接口。使用 SseEmitter 推送 SSE 事件序列：
   * <pre>
   *   event: message
   *   data: {"type":"start","sessionId":1,"title":"..."}
   *
   *   event: message
   *   data: {"type":"delta","content":"你好"}
   *
   *   event: message
   *   data: {"type":"done","sessionId":1,"title":"..."}
   * </pre>
   */
  @PostMapping(value = "/stream", produces = "text/event-stream")
  public SseEmitter stream(
    @RequestAttribute("userId") Long userId,
    @Valid @RequestBody ChatStreamRequest request
  ) {
    SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
    try {
      ChatService.ConversationTicket ticket = chatService.beginTurn(
        userId,
        request.sessionId(),
        request.userMessage()
      );
      return streamTicket(emitter, userId, ticket);
    } catch (Exception exception) {
      return failSse(emitter, exception);
    }
  }

  /** 重新生成：删掉最后一条 AI 回复后重新流式生成，事件序列与 /stream 完全一致。 */
  @PostMapping(value = "/regenerate", produces = "text/event-stream")
  public SseEmitter regenerate(
    @RequestAttribute("userId") Long userId,
    @Valid @RequestBody ChatRegenerateRequest request
  ) {
    SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
    try {
      ChatService.ConversationTicket ticket = chatService.prepareRegenerate(
        userId,
        request.sessionId()
      );
      return streamTicket(emitter, userId, ticket);
    } catch (Exception exception) {
      return failSse(emitter, exception);
    }
  }

  @GetMapping("/conversations")
  public ApiResponse<List<ChatMapper.ConversationSummary>> conversations(
    @RequestAttribute("userId") Long userId
  ) {
    return ApiResponse.success(chatService.listConversations(userId));
  }

  /** 会话历史：默认只返回最近 50 条，用 beforeId 往前翻页。 */
  @GetMapping("/history/{conversationId}")
  public ApiResponse<List<ConversationMessageResponse>> history(
    @RequestAttribute("userId") Long userId,
    @PathVariable Long conversationId,
    @RequestParam(required = false) Long beforeId,
    @RequestParam(defaultValue = "50") int size
  ) {
    return ApiResponse.success(chatService.findHistory(userId, conversationId, beforeId, size));
  }

  @PatchMapping("/conversations/{conversationId}/name")
  public ApiResponse<Void> renameConversation(
    @RequestAttribute("userId") Long userId,
    @PathVariable Long conversationId,
    @Valid @RequestBody RenameConversationRequest request
  ) {
    chatService.renameConversation(userId, conversationId, request);
    return ApiResponse.success(null);
  }

  @PatchMapping("/conversations/{conversationId}/pin")
  public ApiResponse<Void> pinConversation(
    @RequestAttribute("userId") Long userId,
    @PathVariable Long conversationId,
    @Valid @RequestBody PinConversationRequest request
  ) {
    chatService.setPinned(userId, conversationId, Boolean.TRUE.equals(request.pinned()));
    return ApiResponse.success(null);
  }

  @DeleteMapping("/conversations/{conversationId}")
  public ApiResponse<Void> deleteConversation(
    @RequestAttribute("userId") Long userId,
    @PathVariable Long conversationId
  ) {
    chatService.deleteConversation(userId, conversationId);
    return ApiResponse.success(null);
  }

  // ==================== 私有辅助方法 ====================

  /** 生成回复并逐块推送给客户端，结束时把完整回复落库。 */
  private SseEmitter streamTicket(
    SseEmitter emitter,
    Long userId,
    ChatService.ConversationTicket ticket
  ) {
    try {
      emitter.send(buildSseEvent("start", ticketPayload(ticket)));

      List<ChatService.RelatedArticle> relatedArticles = chatService.findRelatedArticles(
        ticket.message()
      );
      if (!relatedArticles.isEmpty()) {
        List<Map<String, Object>> refs = relatedArticles.stream()
          .map(a -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", a.id());
            m.put("title", a.title());
            m.put("summary", a.summary());
            m.put("category", a.category());
            return m;
          })
          .toList();
        emitter.send(buildSseEvent("reference", Map.of("articles", refs)));
      }

      StringBuilder fullReply = new StringBuilder();
      chatService.streamReply(ticket).subscribe(
        chunk -> {
          fullReply.append(chunk);
          sendQuietly(emitter, "delta", Map.of("content", chunk));
        },
        error -> {
          log.warn("流式对话异常结束：{}", error.getMessage(), error);
          sendQuietly(emitter, "error", Map.of("message", describeError(error)));
          emitter.completeWithError(error);
        },
        () -> {
          String reply = fullReply.toString().trim();
          if (!reply.isBlank()) {
            Long matchedArticleId = relatedArticles.isEmpty() ? null : relatedArticles.get(0).id();
            chatService.saveReply(userId, ticket, reply, matchedArticleId);
          }
          sendQuietly(emitter, "done", ticketPayload(ticket));
          emitter.complete();
        }
      );
    } catch (Exception exception) {
      return failSse(emitter, exception);
    }
    return emitter;
  }

  private SseEmitter failSse(SseEmitter emitter, Exception exception) {
    log.warn("流式对话启动失败：{}", exception.getMessage(), exception);
    sendQuietly(emitter, "error", Map.of("message", describeError(exception)));
    emitter.completeWithError(exception);
    return emitter;
  }

  private void sendQuietly(SseEmitter emitter, String type, Map<String, Object> payload) {
    try {
      emitter.send(buildSseEvent(type, payload));
    } catch (IOException | IllegalStateException ignored) {
      // 客户端已断开或流已关闭，忽略
    }
  }

  private SseEmitter.SseEventBuilder buildSseEvent(String type, Map<String, Object> payload) {
    Map<String, Object> event = new HashMap<>(payload);
    event.put("type", type);
    return SseEmitter.event()
      .name("message")
      .data(event);
  }

  private Map<String, Object> ticketPayload(ChatService.ConversationTicket ticket) {
    return Map.of("sessionId", ticket.conversationId(), "title", ticket.title());
  }

  private String describeError(Throwable exception) {
    if (exception instanceof IllegalArgumentException) {
      return exception.getMessage();
    }
    return "咨询服务暂时不可用，请稍后再试";
  }
}