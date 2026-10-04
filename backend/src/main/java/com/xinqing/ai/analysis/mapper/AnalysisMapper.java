package com.xinqing.ai.analysis.mapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 管理端「数据分析」的统计查询。 */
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
}
