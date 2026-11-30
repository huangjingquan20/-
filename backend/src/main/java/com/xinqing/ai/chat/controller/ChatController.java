package com.xinqing.ai.chat.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xinqing.ai.alert.service.CrisisAlertService;
import com.xinqing.ai.cache.AiRateLimiter;
import com.xinqing.ai.chat.dto.ChatRegenerateRequest;
import com.xinqing.ai.chat.dto.ChatStreamRequest;
import com.xinqing.ai.chat.dto.ConversationInsightResponse;
import com.xinqing.ai.chat.dto.ConversationMessageResponse;
import com.xinqing.ai.chat.dto.PinConversationRequest;
import com.xinqing.ai.chat.dto.RenameConversationRequest;
import com.xinqing.ai.chat.mapper.ChatMapper;
import com.xinqing.ai.chat.service.ChatService;
import com.xinqing.ai.chat.service.EmotionAnalyzer;
import com.xinqing.ai.common.ApiResponse;
import com.xinqing.ai.security.TooManyAttemptsException;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.Disposable;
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
  private final CrisisAlertService crisisAlertService;
  private final AiRateLimiter aiRateLimiter;
  private final ObjectMapper objectMapper;

  public ChatController(
    ChatService chatService,
    CrisisAlertService crisisAlertService,
    AiRateLimiter aiRateLimiter,
    ObjectMapper objectMapper
  ) {
    this.chatService = chatService;
    this.crisisAlertService = crisisAlertService;
    this.aiRateLimiter = aiRateLimiter;
    this.objectMapper = objectMapper;
  }

  /**
   * 流式对话接口。使用 SseEmitter 推送 SSE 事件序列：
   * start -> emotion -> reference(optional) -> delta* -> done
   */
  @PostMapping(value = "/stream", produces = "text/event-stream")
  public SseEmitter stream(
    @RequestAttribute("userId") Long userId,
    @Valid @RequestBody ChatStreamRequest request,
    HttpServletResponse response
  ) throws IOException {
    try {
      aiRateLimiter.checkChatLimit(userId);
    } catch (TooManyAttemptsException rateEx) {
      writeRateLimited(response, rateEx.getMessage());
      return null;
    }

    SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
    try {
      ChatService.ConversationTicket ticket = chatService.beginTurn(
        userId,
        request.sessionId(),
        request.userMessage(),
        request.mode()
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
    @Valid @RequestBody ChatRegenerateRequest request,
    HttpServletResponse response
  ) throws IOException {
    try {
      aiRateLimiter.checkChatLimit(userId);
    } catch (TooManyAttemptsException rateEx) {
      writeRateLimited(response, rateEx.getMessage());
      return null;
    }

    SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
    try {
      ChatService.ConversationTicket ticket = chatService.prepareRegenerate(
        userId,
        request.sessionId(),
        request.mode()
      );
      return streamTicket(emitter, userId, ticket);
    } catch (Exception exception) {
      return failSse(emitter, exception);
    }
  }

  /** 生成当前会话的「心灵洞察胶囊」复盘卡片 */
  @PostMapping("/conversations/{conversationId}/insight")
  public ApiResponse<ConversationInsightResponse> insight(
    @RequestAttribute("userId") Long userId,
    @PathVariable Long conversationId
  ) {
    aiRateLimiter.checkInsightLimit(userId);
    return ApiResponse.success(chatService.generateInsight(userId, conversationId));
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

      // 实时情绪感知与危机守护信号推送
      EmotionAnalyzer.EmotionSignal emotion = chatService.analyzeEmotion(ticket.message());
      try {
        crisisAlertService.recordFromSignal(
          userId,
          ticket.conversationId(),
          ticket.message(),
          emotion
        );
      } catch (Exception alertEx) {
        log.warn("写入情绪预警记录失败：{}", alertEx.getMessage());
      }
      Map<String, Object> emotionPayload = new HashMap<>();
      emotionPayload.put("code", emotion.code());
      emotionPayload.put("label", emotion.label());
      emotionPayload.put("aura", emotion.aura());
      emotionPayload.put("breathSuggested", emotion.breathSuggested());
      emotionPayload.put("crisis", emotion.crisis());
      emotionPayload.put("tip", emotion.tip());
      emitter.send(buildSseEvent("emotion", emotionPayload));

      List<ChatService.RelatedArticle> relatedArticles = chatService.findRelatedArticles(
        ticket.message()
      );
      if (!relatedArticles.isEmpty()) {
        List<Map<String, Object>> refs = relatedArticles
          .stream()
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
      AtomicBoolean closed = new AtomicBoolean(false);
      AtomicReference<Disposable> subscriptionRef = new AtomicReference<>();

      Runnable cancelUpstream = () -> {
        closed.set(true);
        Disposable disposable = subscriptionRef.getAndSet(null);
        if (disposable != null && !disposable.isDisposed()) {
          disposable.dispose();
        }
      };

      emitter.onCompletion(cancelUpstream);
      emitter.onTimeout(() -> {
        log.warn("SSE 会话流超时关闭：conversationId={}", ticket.conversationId());
        cancelUpstream.run();
        safeComplete(emitter, closed);
      });
      emitter.onError(ex -> {
        log.debug("SSE 客户端连接异常断开：{}", ex.getMessage());
        cancelUpstream.run();
      });

      Disposable disposable = chatService
        .streamReply(ticket)
        .subscribe(
          chunk -> {
            if (closed.get()) {
              cancelUpstream.run();
              return;
            }
            fullReply.append(chunk);
            if (!sendQuietly(emitter, "delta", Map.of("content", chunk))) {
              cancelUpstream.run();
            }
          },
          error -> {
            log.warn("流式对话异常结束：{}", error.getMessage(), error);
            if (!closed.get()) {
              sendQuietly(emitter, "error", Map.of("message", describeError(error)));
              safeComplete(emitter, closed);
            }
            cancelUpstream.run();
          },
          () -> {
            if (closed.get()) {
              return;
            }
            try {
              String reply = fullReply.toString().trim();
              if (!reply.isBlank()) {
                Long matchedArticleId = relatedArticles.isEmpty()
                  ? null
                  : relatedArticles.get(0).id();
                chatService.saveReply(userId, ticket, reply, matchedArticleId);
              }
              sendQuietly(emitter, "done", ticketPayload(ticket));
            } catch (Exception saveEx) {
              log.error("保存 AI 回复失败：{}", saveEx.getMessage(), saveEx);
              sendQuietly(emitter, "error", Map.of("message", "回复保存失败，请稍后重试"));
            } finally {
              safeComplete(emitter, closed);
              cancelUpstream.run();
            }
          }
        );
      subscriptionRef.set(disposable);
      if (closed.get()) {
        cancelUpstream.run();
      }
    } catch (Exception exception) {
      return failSse(emitter, exception);
    }
    return emitter;
  }

  private SseEmitter failSse(SseEmitter emitter, Exception exception) {
    log.warn("流式对话启动失败：{}", exception.getMessage(), exception);
    sendQuietly(emitter, "error", Map.of("message", describeError(exception)));
    try {
      emitter.complete();
    } catch (IllegalStateException ignored) {
      // 流已关闭
    }
    return emitter;
  }

  private void safeComplete(SseEmitter emitter, AtomicBoolean closed) {
    if (closed.compareAndSet(false, true)) {
      try {
        emitter.complete();
      } catch (IllegalStateException ignored) {
        // 容器已关闭连接
      }
    }
  }

  private boolean sendQuietly(SseEmitter emitter, String type, Map<String, Object> payload) {
    try {
      emitter.send(buildSseEvent(type, payload));
      return true;
    } catch (IOException | IllegalStateException ignored) {
      // 客户端已断开或流已关闭
      return false;
    }
  }

  private SseEmitter.SseEventBuilder buildSseEvent(String type, Map<String, Object> payload) {
    Map<String, Object> event = new HashMap<>(payload);
    event.put("type", type);
    return SseEmitter.event().name("message").data(event);
  }

  private Map<String, Object> ticketPayload(ChatService.ConversationTicket ticket) {
    return Map.of(
      "sessionId",
      ticket.conversationId(),
      "title",
      ticket.title(),
      "mode",
      ticket.mode()
    );
  }

  private void writeRateLimited(HttpServletResponse response, String message) throws IOException {
    response.setStatus(429);
    response.setContentType("application/json;charset=UTF-8");
    response.getWriter().write(objectMapper.writeValueAsString(ApiResponse.failure(429, message)));
  }

  private String describeError(Throwable exception) {
    if (exception instanceof IllegalArgumentException) {
      return exception.getMessage();
    }
    return "咨询服务暂时不可用，请稍后再试";
  }
}
