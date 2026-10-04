package com.xinqing.ai.analysis.service;

import com.xinqing.ai.analysis.dto.AnalysisOverviewResponse;
import com.xinqing.ai.analysis.dto.AnalysisOverviewResponse.StatCard;
import com.xinqing.ai.analysis.dto.AnalysisOverviewResponse.TrendPoint;
import com.xinqing.ai.analysis.mapper.AnalysisMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 管理端「数据分析」概览统计。 */
@Service
public class AnalysisService {

  /** 活跃率口径：最近这些天内有消息往来的用户数 / 总用户数。 */
  private static final int ACTIVE_WINDOW_DAYS = 30;
  private static final long TREND_7D = 7L;
  private static final long TREND_30D = 30L;
  private static final DateTimeFormatter DATE_LABEL = DateTimeFormatter.ofPattern("MM/dd");

  private final AnalysisMapper analysisMapper;

  public AnalysisService(AnalysisMapper analysisMapper) {
    this.analysisMapper = analysisMapper;
  }

  public AnalysisOverviewResponse overview() {
    LocalDate today = LocalDate.now();
    LocalDateTime now = LocalDateTime.now();
    LocalDateTime monthStart = today.withDayOfMonth(1).atStartOfDay();
    LocalDateTime lastMonthStart = monthStart.minusMonths(1);
    LocalDateTime oneMonthAgo = now.minusMonths(1);

    long totalUsers = analysisMapper.countUsers();
    long usersOneMonthAgo = analysisMapper.countUsersBefore(oneMonthAgo);
    long monthConversations = analysisMapper.countConversationsBetween(monthStart, now);
    long lastMonthConversations = analysisMapper.countConversationsBetween(
      lastMonthStart,
      monthStart
    );
    long publishedArticles = analysisMapper.countPublishedArticles();
    long articlesOneMonthAgo = analysisMapper.countPublishedArticlesBefore(oneMonthAgo);

    long activeUsers = analysisMapper.countActiveUsersBetween(
      now.minusDays(ACTIVE_WINDOW_DAYS),
      now
    );
    long previousActiveUsers = analysisMapper.countActiveUsersBetween(
      now.minusDays(ACTIVE_WINDOW_DAYS * 2L),
      now.minusDays(ACTIVE_WINDOW_DAYS)
    );
    double activeRate = round1(percent(activeUsers, totalUsers));
    double previousActiveRate = round1(percent(previousActiveUsers, totalUsers));

    return new AnalysisOverviewResponse(
      new StatCard(totalUsers, growth(totalUsers, usersOneMonthAgo)),
      new StatCard(monthConversations, growth(monthConversations, lastMonthConversations)),
      new StatCard(publishedArticles, growth(publishedArticles, articlesOneMonthAgo)),
      new StatCard(activeRate, round1(activeRate - previousActiveRate)),
      trend(today, TREND_7D),
      trend(today, TREND_30D)
    );
  }

  /** 生成从 start 到今天、中间没有数据的日期补 0 的完整趋势。 */
  private List<TrendPoint> trend(LocalDate today, long days) {
    LocalDate start = today.minusDays(days - 1L);
    Map<LocalDate, Long> counts = new HashMap<>();
    List<AnalysisMapper.DailyCountRow> rows = analysisMapper.countConversationsByDay(
      start.atStartOfDay(),
      today.plusDays(1).atStartOfDay()
    );
    for (AnalysisMapper.DailyCountRow row : rows) {
      if (row.getDay() != null) {
        counts.put(row.getDay(), row.getTotal());
      }
    }

    List<TrendPoint> points = new ArrayList<>((int) days);
    for (int i = 0; i < days; i++) {
      LocalDate date = start.plusDays(i);
      points.add(
        new TrendPoint(date.toString(), date.format(DATE_LABEL), counts.getOrDefault(date, 0L))
      );
    }
    return points;
  }

  /** 环比增长百分比；上期为 0 时没有可比基数，返回 null 而不是编造增长率。 */
  private Double growth(long current, long previous) {
    if (previous <= 0) {
      return null;
    }
    return round1((current - previous) * 100.0 / previous);
  }

  private double percent(long part, long total) {
    return total <= 0 ? 0 : part * 100.0 / total;
  }

  private double round1(double value) {
    return Math.round(value * 10.0) / 10.0;
  }
}
