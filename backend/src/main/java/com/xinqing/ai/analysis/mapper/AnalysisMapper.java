package com.xinqing.ai.analysis.mapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 管理端「数据分析」的多维统计查询。 */
@Mapper
public interface AnalysisMapper {

  @Select("SELECT COUNT(*) FROM sys_user")
  long countUsers();

  @Select("SELECT COUNT(*) FROM sys_user WHERE created_at < #{before}")
  long countUsersBefore(@Param("before") LocalDateTime before);

  @Select(
    """
    SELECT COUNT(*) FROM conversation
    WHERE created_at >= #{start} AND created_at < #{end}
    """
  )
  long countConversationsBetween(
    @Param("start") LocalDateTime start,
    @Param("end") LocalDateTime end
  );

  @Select("SELECT COUNT(*) FROM knowledge_article WHERE status = '已发布'")
  long countPublishedArticles();

  @Select(
    """
    SELECT COUNT(*) FROM knowledge_article
    WHERE status = '已发布' AND created_at < #{before}
    """
  )
  long countPublishedArticlesBefore(@Param("before") LocalDateTime before);

  @Select(
    """
    SELECT COUNT(DISTINCT user_id) FROM chat_message
    WHERE created_at >= #{start} AND created_at < #{end}
    """
  )
  long countActiveUsersBetween(
    @Param("start") LocalDateTime start,
    @Param("end") LocalDateTime end
  );

  @Select(
    """
    SELECT DATE(created_at) AS day, COUNT(*) AS total
    FROM conversation
    WHERE created_at >= #{start} AND created_at < #{end}
    GROUP BY DATE(created_at)
    ORDER BY day
    """
  )
  List<DailyCountRow> countConversationsByDay(
    @Param("start") LocalDateTime start,
    @Param("end") LocalDateTime end
  );

  @Select(
    """
    SELECT mood_code AS code, COUNT(*) AS total
    FROM mood_log
    GROUP BY mood_code
    ORDER BY total DESC
    """
  )
  List<MoodCountRow> countMoodDistribution();

  @Select(
    """
    SELECT HOUR(created_at) AS hourOfDay, COUNT(*) AS total
    FROM chat_message
    WHERE LOWER(role) = 'user'
    GROUP BY HOUR(created_at)
    ORDER BY hourOfDay ASC
    """
  )
  List<HourlyCountRow> countMessagesByHour();

  @Select(
    """
    SELECT c.id AS conversationId,
           COALESCE(u.username, '未知用户') AS username,
           COALESCE(NULLIF(c.name, ''), NULLIF(c.title, ''), '未命名会话') AS title,
           (SELECT COUNT(*) FROM chat_message cm WHERE cm.conversation_id = c.id) AS messageCount,
           c.updated_at AS updatedAt
    FROM conversation c
    LEFT JOIN sys_user u ON u.id = c.user_id
    ORDER BY c.updated_at DESC, c.id DESC
    LIMIT 5
    """
  )
  List<RecentSessionRow> findRecentSessions();

  @Select("SELECT COUNT(*) FROM crisis_alert WHERE status = 'PENDING'")
  long countPendingAlerts();

  class DailyCountRow {

    private LocalDate day;
    private long total;

    public LocalDate getDay() {
      return day;
    }

    public void setDay(LocalDate day) {
      this.day = day;
    }

    public long getTotal() {
      return total;
    }

    public void setTotal(long total) {
      this.total = total;
    }
  }

  class MoodCountRow {

    private String code;
    private long total;

    public String getCode() {
      return code;
    }

    public void setCode(String code) {
      this.code = code;
    }

    public long getTotal() {
      return total;
    }

    public void setTotal(long total) {
      this.total = total;
    }
  }

  class HourlyCountRow {

    private int hourOfDay;
    private long total;

    public int getHourOfDay() {
      return hourOfDay;
    }

    public void setHourOfDay(int hourOfDay) {
      this.hourOfDay = hourOfDay;
    }

    public long getTotal() {
      return total;
    }

    public void setTotal(long total) {
      this.total = total;
    }
  }

  class RecentSessionRow {

    private Long conversationId;
    private String username;
    private String title;
    private int messageCount;
    private LocalDateTime updatedAt;

    public Long getConversationId() {
      return conversationId;
    }

    public void setConversationId(Long conversationId) {
      this.conversationId = conversationId;
    }

    public String getUsername() {
      return username;
    }

    public void setUsername(String username) {
      this.username = username;
    }

    public String getTitle() {
      return title;
    }

    public void setTitle(String title) {
      this.title = title;
    }

    public int getMessageCount() {
      return messageCount;
    }

    public void setMessageCount(int messageCount) {
      this.messageCount = messageCount;
    }

    public LocalDateTime getUpdatedAt() {
      return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
      this.updatedAt = updatedAt;
    }
  }
}
