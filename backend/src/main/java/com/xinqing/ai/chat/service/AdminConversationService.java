package com.xinqing.ai.chat.service;

import com.xinqing.ai.chat.dto.AdminConversationResponse;
import com.xinqing.ai.chat.dto.ConversationDetailResponse;
import com.xinqing.ai.chat.dto.ConversationMessageResponse;
import com.xinqing.ai.chat.mapper.ChatMapper;
import com.xinqing.ai.common.PageResponse;
import com.xinqing.ai.security.SensitiveDataCipher;
import com.xinqing.ai.security.SqlLikeEscape;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/** 管理端「咨询记录」相关查询。 */
@Service
public class AdminConversationService {

  /** 最近这段时间内还有消息往来的会话算「进行中」，其余算「已完成」。 */
  private static final int ACTIVE_WINDOW_MINUTES = 30;
  private static final int DEFAULT_PAGE_SIZE = 10;
  private static final int MAX_PAGE_SIZE = 200;
  /** 导出的行数上限，避免一次把整张表读进内存。 */
  private static final int EXPORT_LIMIT = 5000;
  private static final String EXPORT_HEADER = "用户,咨询主题,咨询师,时长,咨询时间,状态,消息数";
  private static final DateTimeFormatter EXPORT_TIME_FORMAT = DateTimeFormatter.ofPattern(
    "yyyy-MM-dd HH:mm:ss"
  );

  private final ChatMapper chatMapper;
  private final SensitiveDataCipher sensitiveDataCipher;

  public AdminConversationService(ChatMapper chatMapper) {
    this(chatMapper, null);
  }

  @Autowired
  public AdminConversationService(
    ChatMapper chatMapper,
    SensitiveDataCipher sensitiveDataCipher
  ) {
    this.chatMapper = chatMapper;
    this.sensitiveDataCipher = sensitiveDataCipher;
  }

  public PageResponse<AdminConversationResponse> findPage(
    String keyword,
    String status,
    int page,
    int size
  ) {
    int safePage = Math.max(1, page);
    int safeSize = Math.min(MAX_PAGE_SIZE, Math.max(1, size <= 0 ? DEFAULT_PAGE_SIZE : size));
    String safeKeyword = normalizeKeyword(keyword);
    Boolean activeOnly = normalizeActiveOnly(status);
    LocalDateTime activeSince = LocalDateTime.now().minusMinutes(ACTIVE_WINDOW_MINUTES);

    long total = chatMapper.countAdminConversations(safeKeyword, activeOnly, activeSince);
    List<AdminConversationResponse> records = chatMapper
      .findAdminConversationPage(
        safeKeyword,
        activeOnly,
        activeSince,
        safeSize,
        (safePage - 1) * safeSize
      )
      .stream()
      .map(row -> toResponse(row, activeSince))
      .toList();
    return new PageResponse<>(total, safePage, safeSize, records);
  }

  public ConversationDetailResponse findById(Long conversationId) {
    ChatMapper.ConversationDetailRow summary = chatMapper.findConversationDetail(conversationId);
    if (summary == null) {
      throw new IllegalArgumentException("咨询会话不存在");
    }
    List<ConversationMessageResponse> messages = chatMapper
      .findMessages(conversationId)
      .stream()
      .map(
        row -> {
          List<ChatService.RelatedArticle> refs = List.of();
          if (row.getArticleId() != null && row.getArticleTitle() != null) {
            refs = List.of(new ChatService.RelatedArticle(
              row.getArticleId(),
              row.getArticleTitle(),
              row.getArticleSummary(),
              row.getArticleCategory()
            ));
          }
          String plainContent = sensitiveDataCipher == null
            ? row.getContent()
            : sensitiveDataCipher.decrypt(row.getContent());
          return new ConversationMessageResponse(
            row.getId(),
            row.getRole(),
            plainContent,
            row.getCreatedAt(),
            refs
          );
        }
      )
      .toList();
    return new ConversationDetailResponse(
      summary.getConversationId(),
      summary.getUsername(),
      summary.getStartedAt(),
      summary.getMessageCount(),
      messages
    );
  }

  private AdminConversationResponse toResponse(
    ChatMapper.ConversationAdminRow row,
    LocalDateTime activeSince
  ) {
    return new AdminConversationResponse(
      row.getConversationId(),
      row.getUserId(),
      row.getUsername(),
      row.getTitle(),
      row.getMessageCount(),
      row.getDurationMinutes(),
      row.getStartedAt(),
      row.getUpdatedAt(),
      isActive(row, activeSince) ? "ACTIVE" : "CLOSED"
    );
  }

  /** 导出当前筛选条件下的全部记录（最多 EXPORT_LIMIT 条），返回不带 BOM 的 CSV 文本。 */
  public String exportCsv(String keyword, String status) {
    String safeKeyword = normalizeKeyword(keyword);
    Boolean activeOnly = normalizeActiveOnly(status);
    LocalDateTime activeSince = LocalDateTime.now().minusMinutes(ACTIVE_WINDOW_MINUTES);

    List<ChatMapper.ConversationAdminRow> rows = chatMapper.findAdminConversations(
      safeKeyword,
      activeOnly,
      activeSince,
      EXPORT_LIMIT
    );

    StringBuilder csv = new StringBuilder(EXPORT_HEADER).append("\r\n");
    for (ChatMapper.ConversationAdminRow row : rows) {
      AdminConversationResponse record = toResponse(row, activeSince);
      LocalDateTime time = record.updatedAt() == null ? record.startedAt() : record.updatedAt();
      csv
        .append(csvCell(record.username()))
        .append(',')
        .append(csvCell(record.title()))
        .append(',')
        .append(csvCell("心晴 AI"))
        .append(',')
        .append(csvCell(formatDuration(record.durationMinutes())))
        .append(',')
        .append(csvCell(time == null ? "" : EXPORT_TIME_FORMAT.format(time)))
        .append(',')
        .append(csvCell("ACTIVE".equals(record.status()) ? "进行中" : "已完成"))
        .append(',')
        .append(csvCell(String.valueOf(record.messageCount())))
        .append("\r\n");
    }
    return csv.toString();
  }

  private static boolean isActive(
    ChatMapper.ConversationAdminRow row,
    LocalDateTime activeSince
  ) {
    return row.getUpdatedAt() != null && !row.getUpdatedAt().isBefore(activeSince);
  }

  private static String formatDuration(Integer minutes) {
    if (minutes == null || minutes < 0) {
      return "—";
    }
    if (minutes == 0) {
      return "<1 分钟";
    }
    if (minutes < 60) {
      return minutes + " 分钟";
    }
    return (minutes / 60) + " 小时 " + (minutes % 60) + " 分钟";
  }

  /** 防护 CSV 公式注入（CWE-1236）并做标准引号转义 */
  static String csvCell(String value) {
    String text = value == null ? "" : value;
    if (!text.isEmpty()) {
      char first = text.charAt(0);
      if (
        first == '=' ||
        first == '+' ||
        first == '-' ||
        first == '@' ||
        first == '\t' ||
        first == '\r'
      ) {
        text = "'" + text;
      }
    }
    return text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")
      ? "\"" + text.replace("\"", "\"\"") + "\""
      : text;
  }

  private String normalizeKeyword(String keyword) {
    return SqlLikeEscape.escape(keyword);
  }

  private Boolean normalizeActiveOnly(String status) {
    if ("ACTIVE".equalsIgnoreCase(status)) {
      return Boolean.TRUE;
    }
    if ("CLOSED".equalsIgnoreCase(status)) {
      return Boolean.FALSE;
    }
    return null;
  }
}
