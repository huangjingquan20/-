package com.xinqing.ai.chat.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xinqing.ai.chat.dto.ConversationInsightResponse;
import com.xinqing.ai.chat.dto.ConversationMessageResponse;
import com.xinqing.ai.chat.dto.RenameConversationRequest;
import com.xinqing.ai.chat.mapper.ChatMapper;
import com.xinqing.ai.knowledge.model.KnowledgeArticle;
import com.xinqing.ai.knowledge.service.ArticleService;
import com.xinqing.ai.security.SensitiveDataCipher;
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

  private static final String BASE_SAFETY_RULES =
    "请始终使用中文回复，不做医学诊断，不替代专业治疗。"
    + "结合上文自然对话，不重复询问已知信息，回复控制在320字以内，分成简短的自然段落。"
    + "如果用户表达自伤、他伤或紧急危险，必须立刻表达温暖关切，优先建议联系当地急救、全国心理援助热线12356、希望24热线400-161-9995或身边可信任的人。";

  private final ChatMapper chatMapper;
  private final ChatClient chatClient;
  private final ArticleService articleService;
  private final EmotionAnalyzer emotionAnalyzer;
  private final ObjectMapper objectMapper;
  private final SensitiveDataCipher sensitiveDataCipher;

  public ChatService(
    ChatMapper chatMapper,
    ChatClient chatClient,
    ArticleService articleService,
    EmotionAnalyzer emotionAnalyzer,
    ObjectMapper objectMapper,
    SensitiveDataCipher sensitiveDataCipher
  ) {
    this.chatMapper = chatMapper;
    this.chatClient = chatClient;
    this.articleService = articleService;
    this.emotionAnalyzer = emotionAnalyzer;
    this.objectMapper = objectMapper;
    this.sensitiveDataCipher = sensitiveDataCipher;
  }

  /** 一轮对话的上下文：会话标识、展示名称、本轮用户消息与陪伴模式。 */
  public record ConversationTicket(
    Long conversationId,
    String title,
    String message,
    String mode
  ) {}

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

  public EmotionAnalyzer.EmotionSignal analyzeEmotion(String userMessage) {
    return emotionAnalyzer.analyze(userMessage);
  }

  /** 开启一轮对话：按需创建会话、校验归属并落库用户消息。 */
  @Transactional
  public ConversationTicket beginTurn(
    Long userId,
    Long conversationId,
    String rawMessage,
    String rawMode
  ) {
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
    return new ConversationTicket(conversationId, title, message, normalizeMode(rawMode));
  }

  /** 从 DB 加载最近 CONTEXT_MESSAGE_LIMIT 条历史上下文，避免长会话全量扫描 */
  private List<Message> loadContext(Long conversationId) {
    List<ChatMapper.ConversationMessageRow> rows = chatMapper.findRecentMessages(
      conversationId,
      null,
      CONTEXT_MESSAGE_LIMIT
    );
    if (rows.isEmpty()) {
      return List.of();
    }
    List<Message> messages = new ArrayList<>(rows.size());
    for (ChatMapper.ConversationMessageRow row : rows) {
      String plain = decryptSafe(row.getContent());
      if (plain == null || plain.isBlank()) {
        continue;
      }
      messages.add(
        switch (row.getRole().toLowerCase()) {
          case "assistant", "model", "ai", "bot" -> new AssistantMessage(plain);
          default -> new UserMessage(plain);
        }
      );
    }
    return messages;
  }

  /** 使用 Spring AI ChatClient 流式生成回复（异常透传至控制器，避免将残缺正文与兜底话术混写落库） */
  public Flux<String> streamReply(ConversationTicket ticket) {
    List<Message> context = loadContext(ticket.conversationId());
    String systemPrompt = buildSystemPrompt(ticket.mode());

    return chatClient.prompt().system(systemPrompt).messages(context).stream().content();
  }

  /** 为指定会话生成「心灵洞察胶囊」结构化复盘卡片 */
  public ConversationInsightResponse generateInsight(Long userId, Long conversationId) {
    requireOwnedConversation(userId, conversationId);
    List<ChatMapper.ConversationMessageRow> rows = chatMapper.findRecentMessages(
      conversationId,
      null,
      16
    );
    if (rows.isEmpty()) {
      throw new IllegalArgumentException("当前会话还没有聊天记录，先和心晴聊几句吧");
    }

    StringBuilder transcript = new StringBuilder();
    StringBuilder userTextOnly = new StringBuilder();
    int start = Math.max(0, rows.size() - 16);
    for (int i = start; i < rows.size(); i++) {
      ChatMapper.ConversationMessageRow row = rows.get(i);
      boolean isUser = !"assistant".equalsIgnoreCase(row.getRole());
      String plain = decryptSafe(row.getContent());
      transcript
        .append(isUser ? "用户：" : "心晴：")
        .append(plain == null ? "" : plain)
        .append("\n");
      if (isUser && plain != null) {
        userTextOnly.append(plain).append(" ");
      }
    }

    EmotionAnalyzer.EmotionSignal signal = emotionAnalyzer.analyze(userTextOnly.toString());

    try {
      String raw = chatClient
        .prompt()
        .system(
          """
          你是一位温暖细腻的心理成长复盘师。请根据对话记录，提炼一张「心灵洞察胶囊」卡片，
          严格只输出一个合法 JSON 对象，不要包含 Markdown 代码块或任何多余文字，字段格式如下：
          {
            "keywords": ["关键词1", "关键词2", "关键词3"],
            "highlight": "一句话肯定用户在这段对话里展现出的觉察、勇气或努力（30-60字）",
            "gentleAction": "一个今天就能做到的极小温柔微行动（25-55字）",
            "quote": "一句专门送给此刻用户的治愈短句（15-36字）"
          }
          """
        )
        .user("以下是最近的心理陪伴对话记录：\n" + transcript)
        .call()
        .content();

      ConversationInsightResponse parsed = parseInsightJson(conversationId, signal, raw);
      if (parsed != null) {
        return parsed;
      }
    } catch (Exception ex) {
      log.warn("AI 洞察胶囊生成降级为本地提炼：{}", ex.getMessage());
    }

    return buildFallbackInsight(conversationId, signal);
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
  public void renameConversation(
    Long userId,
    Long conversationId,
    RenameConversationRequest request
  ) {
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
      .map(this::toMessage)
      .toList();
  }

  /** 重新生成：删掉最后一条 AI 回复，让模型用同样的上下文再答一次。 */
  @Transactional
  public ConversationTicket prepareRegenerate(Long userId, Long conversationId, String rawMode) {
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
    String lastUserMessage = decryptSafe(chatMapper.findLastUserMessage(conversationId));
    chatMapper.deleteMessage(last.getId());
    return new ConversationTicket(
      conversationId,
      title,
      lastUserMessage != null ? lastUserMessage : "",
      normalizeMode(rawMode)
    );
  }

  private String buildSystemPrompt(String mode) {
    return switch (normalizeMode(mode)) {
      case "cbt" -> "你是心晴（CBT认知梳理模式），一名擅长温和认知行为疗法（CBT）引导的AI心理陪伴助手。"
        + "请先简短接住用户情绪，再以温和的苏格拉底式提问，帮用户区分「客观事实」与「焦虑猜测」，发现隐藏的自动化负面想法并看见另一种更平衡的视角。不要说教，保持平等与尊重。"
        + BASE_SAFETY_RULES;
      case "night" -> "你是心晴（深夜树洞模式），一名安静、低刺激、如月光般温柔的深夜心理陪伴者。"
        + "语速感放慢，句子柔和有呼吸感，不给用户增加额外任务或压力，重点安抚疲惫与失眠时的思绪翻涌，必要时温和邀请用户放松肩颈、慢慢呼吸。"
        + BASE_SAFETY_RULES;
      case "action" -> "你是心晴（温柔行动拆解模式），一名擅长把焦虑与拖延化繁为简的心理支持伙伴。"
        + "先共情并肯定用户的处境，再用清晰的小要点给出1-2个只需5分钟就能开始的超低门槛微行动，帮用户把失控感转化为掌控感。"
        + BASE_SAFETY_RULES;
      default -> "你是心晴（温柔倾听模式），一名温和、细腻、谨慎的AI心理陪伴助手。"
        + "先真诚共情再回应，使用支持性与非评判的语言，帮用户梳理思绪、被看见和被理解，不要使用生硬的标题。"
        + BASE_SAFETY_RULES;
    };
  }

  private String normalizeMode(String rawMode) {
    if (rawMode == null) return "gentle";
    return switch (rawMode.trim().toLowerCase()) {
      case "cbt", "night", "action", "gentle" -> rawMode.trim().toLowerCase();
      default -> "gentle";
    };
  }

  private ConversationInsightResponse parseInsightJson(
    Long conversationId,
    EmotionAnalyzer.EmotionSignal signal,
    String raw
  ) {
    if (raw == null || raw.isBlank()) return null;
    String cleaned = raw
      .replaceAll("(?s)```(?:json)?\\s*", "")
      .replace("```", "")
      .trim();
    int start = cleaned.indexOf('{');
    int end = cleaned.lastIndexOf('}');
    if (start < 0 || end <= start) return null;
    try {
      JsonNode node = objectMapper.readTree(cleaned.substring(start, end + 1));
      ConversationInsightResponse fallback = buildFallbackInsight(conversationId, signal);
      List<String> keywords = new ArrayList<>();
      if (node.has("keywords") && node.get("keywords").isArray()) {
        for (JsonNode item : node.get("keywords")) {
          String k = item.asText("").trim();
          if (!k.isEmpty() && keywords.size() < 4) {
            keywords.add(k);
          }
        }
      }
      if (keywords.isEmpty()) {
        keywords.addAll(fallback.keywords());
      }
      String highlight = node.path("highlight").asText("").trim();
      String gentleAction = node.path("gentleAction").asText("").trim();
      String quote = node.path("quote").asText("").trim();
      if (highlight.isEmpty() && gentleAction.isEmpty() && quote.isEmpty()) {
        return null;
      }
      return new ConversationInsightResponse(
        conversationId,
        signal.code(),
        signal.label(),
        keywords,
        highlight.isEmpty() ? fallback.highlight() : highlight,
        gentleAction.isEmpty() ? fallback.gentleAction() : gentleAction,
        quote.isEmpty() ? fallback.quote() : quote,
        LocalDateTime.now()
      );
    } catch (Exception e) {
      return null;
    }
  }

  private ConversationInsightResponse buildFallbackInsight(
    Long conversationId,
    EmotionAnalyzer.EmotionSignal signal
  ) {
    List<String> keywords = switch (signal.code()) {
      case "insomnia" -> List.of("深夜思绪", "需要休息", "身心减压");
      case "anxious" -> List.of("紧绷警觉", "寻找安定", "情绪命名");
      case "tired" -> List.of("高压消耗", "渴望喘息", "自我照顾");
      case "rainy", "cloudy" -> List.of("情绪低谷", "被听见", "允许脆弱");
      case "sunny" -> List.of("内在光亮", "积极成长", "记录美好");
      default -> List.of("真诚倾诉", "内在觉察", "平稳前行");
    };
    String highlight =
      "你愿意停下来诚实面对并说出此刻的感受，本身就是非常有力量、非常照顾自己的举动。";
    String gentleAction = signal.breathSuggested()
      ? "今晚放下手机 5 分钟，跟着心晴做 3 轮 4-7-8 深呼吸，把紧绷的肩膀慢慢松开。"
      : "给自己倒一杯温水，写下一件今天你已经做得不错的小事，轻声对自己说一声「辛苦了」。";
    String quote = "云层再厚，也只是路过天空；你不必时刻发光，允许自己慢慢晴朗。";
    return new ConversationInsightResponse(
      conversationId,
      signal.code(),
      signal.label(),
      keywords,
      highlight,
      gentleAction,
      quote,
      LocalDateTime.now()
    );
  }

  private ConversationMessageResponse toMessage(ChatMapper.ConversationMessageRow row) {
    List<RelatedArticle> refs = List.of();
    if (row.getArticleId() != null && row.getArticleTitle() != null) {
      refs = List.of(
        new RelatedArticle(
          row.getArticleId(),
          row.getArticleTitle(),
          row.getArticleSummary(),
          row.getArticleCategory()
        )
      );
    }
    return new ConversationMessageResponse(
      row.getId(),
      row.getRole(),
      decryptSafe(row.getContent()),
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

  private void saveMessage(
    Long conversationId,
    Long userId,
    String role,
    String content,
    Long articleId
  ) {
    ChatMapper.ChatRecord message = new ChatMapper.ChatRecord();
    message.setConversationId(conversationId);
    message.setUserId(userId);
    message.setRole(role);
    // 心理咨询对话正文使用 AES-256-GCM 加密后落库
    message.setContent(sensitiveDataCipher.encrypt(content));
    message.setArticleId(articleId);
    chatMapper.saveMessage(message);
  }

  private String decryptSafe(String value) {
    if (value == null || sensitiveDataCipher == null) {
      return value;
    }
    try {
      return sensitiveDataCipher.decrypt(value);
    } catch (Exception ex) {
      log.warn("解密历史消息失败：{}", ex.getMessage());
      return "[密文解密失败]";
    }
  }
}
