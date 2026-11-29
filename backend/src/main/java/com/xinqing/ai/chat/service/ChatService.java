package com.xinqing.ai.chat.service;

import com.xinqing.ai.chat.dto.ConversationMessageResponse;
import com.xinqing.ai.chat.dto.RenameConversationRequest;
import com.xinqing.ai.chat.mapper.ChatMapper;
import com.xinqing.ai.knowledge.model.KnowledgeArticle;
import com.xinqing.ai.knowledge.service.ArticleService;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;

@Service
public class ChatService {

  private static final Logger log = LoggerFactory.getLogger(ChatService.class);
  private static final DateTimeFormatter DEFAULT_TITLE_FORMAT = DateTimeFormatter.ofPattern(
    "yyyy-MM-dd HH:mm"
  );
  private static final int TITLE_MAX_LENGTH = 30;
  private static final int CONTEXT_MESSAGE_LIMIT = 20;
  private static final int DEFAULT_HISTORY_PAGE_SIZE = 50;
  private static final int MAX_HISTORY_PAGE_SIZE = 200;
  private static final String FALLBACK_REPLY =
    "抱歉，我这边的思考服务暂时没有响应，没能及时回你。你说的这句话我已经记下了，"
    + "可以稍后再和我说说，也可以先喝口水、做几次深呼吸照顾一下自己。";
  private static final String SYSTEM_PROMPT =
    "你是心晴，一名温和、谨慎的AI心理陪伴助手。请始终使用中文回复，先共情再回应，"
    + "使用支持性语言，把回复控制在300字以内，分成简短的自然段落，不要使用标题或医学诊断，"
    + "不替代专业治疗。可以结合上文继续对话，不要重复询问已经了解的信息。"
    + "如果用户表达自伤、他伤或紧急危险，优先建议立即联系当地急救、危机热线或身边可信任的人。";

  private final ChatMapper chatMapper;
  private final ChatClient chatClient;
  private final ArticleService articleService;

  public ChatService(ChatMapper chatMapper, ChatClient chatClient, ArticleService articleService) {
    this.chatMapper = chatMapper;
    this.chatClient = chatClient;
    this.articleService = articleService;
  }

  /** 一轮对话的上下文：会话标识、展示名称和本轮用户消息。 */
  public record ConversationTicket(Long conversationId, String title, String message) {}

  public record RelatedArticle(Long id, String title, String summary, String category) {
    public static RelatedArticle from(KnowledgeArticle article) {
      return new RelatedArticle(
        article.getId(),
        article.getTitle(),
        article.getSummary(),
        article.getCategory()
      );
    }
  }

  public List<RelatedArticle> findRelatedArticles(String userMessage) {
    return articleService.matchByMessage(userMessage, 1)
      .stream()
      .map(RelatedArticle::from)
      .toList();
  }

  /** 开启一轮对话：按需创建会话、校验归属并落库用户消息。 */
  @Transactional
  public ConversationTicket beginTurn(Long userId, Long conversationId, String rawMessage) {
    String message = rawMessage == null ? "" : rawMessage.trim();
    if (message.isEmpty()) {
      throw new IllegalArgumentException("消息内容不能为空");
    }

    String title;
    if (conversationId == null) {
      title = buildConversationTitle(message);
      ChatMapper.ChatRecord conversation = new ChatMapper.ChatRecord();
      conversation.setUserId(userId);
      conversation.setTitle(title);
      chatMapper.createConversation(conversation);
      conversationId = conversation.getConversationId();
    } else {
      title = chatMapper.findConversationTitle(conversationId, userId);
      if (title == null) {
        throw new IllegalArgumentException("咨询会话不存在或无权访问");
      }
    }

    saveMessage(conversationId, userId, "user", message, null);
    chatMapper.touchConversation(conversationId, userId);
    return new ConversationTicket(conversationId, title, message);
  }

  /** 从 DB 加载历史上下文，转为 Spring AI Message 列表 */
  private List<Message> loadContext(Long conversationId) {
    List<ChatMapper.ConversationMessageRow> rows = chatMapper.findMessages(conversationId);
    if (rows.isEmpty()) {
      return List.of();
    }
    List<Message> messages = new ArrayList<>();
    int count = 0;
    for (int i = rows.size() - 1; i >= 0 && count < CONTEXT_MESSAGE_LIMIT; i--, count++) {
      ChatMapper.ConversationMessageRow row = rows.get(i);
      if (row.getContent() == null || row.getContent().isBlank()) {
        continue;
      }
      messages.add(0, switch (row.getRole().toLowerCase()) {
        case "assistant", "model", "ai", "bot" -> new AssistantMessage(row.getContent());
        default -> new UserMessage(row.getContent());
      });
    }
    return messages;
  }

  /** 使用 Spring AI ChatClient 流式生成回复 */
  public Flux<String> streamReply(ConversationTicket ticket) {
    List<Message> context = loadContext(ticket.conversationId());

    return chatClient.prompt()
      .system(SYSTEM_PROMPT)
      .messages(context)
      .stream()
      .content()
      .onErrorResume(error -> {
        log.warn("Spring AI 流式生成失败：{}", error.getMessage(), error);
        return Flux.just(FALLBACK_REPLY);
      });
  }

  /** 保存 AI 回复及推荐文章到数据库 */
  @Transactional
  public void saveReply(Long userId, ConversationTicket ticket, String reply, Long articleId) {
    if (reply == null || reply.isBlank()) {
      log.warn("AI 回复内容为空，跳过保存");
      return;
    }
    saveMessage(ticket.conversationId(), userId, "assistant", reply, articleId);
    chatMapper.touchConversation(ticket.conversationId(), userId);
  }

  @Transactional
  public void renameConversation(Long userId, Long conversationId, RenameConversationRequest request) {
    String name = request.name() == null ? "" : request.name().trim();
    if (name.isEmpty()) {
      throw new IllegalArgumentException("会话名称不能为空");
    }
    if (name.length() > 100) {
      throw new IllegalArgumentException("会话名称不能超过100个字符");
    }
    requireOwnedConversation(userId, conversationId);
    chatMapper.renameConversation(conversationId, userId, name);
  }

  @Transactional
  public void setPinned(Long userId, Long conversationId, boolean pinned) {
    requireOwnedConversation(userId, conversationId);
    chatMapper.updatePinned(conversationId, userId, pinned);
  }

  @Transactional
  public void deleteConversation(Long userId, Long conversationId) {
    requireOwnedConversation(userId, conversationId);
    chatMapper.deleteMessages(conversationId);
    chatMapper.deleteConversation(conversationId, userId);
  }

  public List<ChatMapper.ConversationSummary> listConversations(Long userId) {
    return chatMapper.findConversationsByUser(userId);
  }

  /** 只取最近 size 条消息，beforeId 用于往前翻页，避免长会话一次性全量加载。 */
  public List<ConversationMessageResponse> findHistory(
    Long userId,
    Long conversationId,
    Long beforeId,
    int size
  ) {
    requireOwnedConversation(userId, conversationId);
    int limit = Math.min(
      MAX_HISTORY_PAGE_SIZE,
      Math.max(1, size <= 0 ? DEFAULT_HISTORY_PAGE_SIZE : size)
    );
    return chatMapper
      .findRecentMessages(conversationId, beforeId, limit)
      .stream()
      .map(ChatService::toMessage)
      .toList();
  }

  /** 重新生成：删掉最后一条 AI 回复，让模型用同样的上下文再答一次。 */
  @Transactional
  public ConversationTicket prepareRegenerate(Long userId, Long conversationId) {
    String title = chatMapper.findConversationTitle(conversationId, userId);
    if (title == null) {
      throw new IllegalArgumentException("咨询会话不存在或无权访问");
    }
    ChatMapper.ConversationMessageRow last = chatMapper.findLastMessage(conversationId);
    if (last == null) {
      throw new IllegalArgumentException("当前会话还没有可以重新生成的回复");
    }
    if (!"assistant".equalsIgnoreCase(last.getRole())) {
      throw new IllegalArgumentException("最后一条不是 AI 回复，无法重新生成");
    }
    String lastUserMessage = chatMapper.findLastUserMessage(conversationId);
    chatMapper.deleteMessage(last.getId());
    return new ConversationTicket(conversationId, title, lastUserMessage != null ? lastUserMessage : "");
  }

  private static ConversationMessageResponse toMessage(ChatMapper.ConversationMessageRow row) {
    List<RelatedArticle> refs = List.of();
    if (row.getArticleId() != null && row.getArticleTitle() != null) {
      refs = List.of(new RelatedArticle(
        row.getArticleId(),
        row.getArticleTitle(),
        row.getArticleSummary(),
        row.getArticleCategory()
      ));
    }
    return new ConversationMessageResponse(
      row.getId(),
      row.getRole(),
      row.getContent(),
      row.getCreatedAt(),
      refs
    );
  }

  private void requireOwnedConversation(Long userId, Long conversationId) {
    if (conversationId == null || chatMapper.countOwnedConversation(conversationId, userId) == 0) {
      throw new IllegalArgumentException("咨询会话不存在或无权访问");
    }
  }

  private String buildConversationTitle(String message) {
    String flattened = message.replaceAll("\\s+", " ").trim();
    if (flattened.isEmpty()) {
      return DEFAULT_TITLE_FORMAT.format(LocalDateTime.now());
    }
    return flattened.length() <= TITLE_MAX_LENGTH
      ? flattened
      : flattened.substring(0, TITLE_MAX_LENGTH);
  }

  private void saveMessage(Long conversationId, Long userId, String role, String content, Long articleId) {
    ChatMapper.ChatRecord message = new ChatMapper.ChatRecord();
    message.setConversationId(conversationId);
    message.setUserId(userId);
    message.setRole(role);
    message.setContent(content);
    message.setArticleId(articleId);
    chatMapper.saveMessage(message);
  }
}