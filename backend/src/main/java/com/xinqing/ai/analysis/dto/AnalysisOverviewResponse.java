package com.xinqing.ai.analysis.dto;

import java.time.LocalDateTime;
import java.util.List;

/** 管理端「数据分析」多维概览数据，所有字段都来自数据库实时查询。 */
public record AnalysisOverviewResponse(
  StatCard totalUsers,
  StatCard monthConversations,
  StatCard publishedArticles,
  StatCard activeRate,
  List<TrendPoint> trend7d,
  List<TrendPoint> trend30d,
  List<MoodSlice> moodDistribution,
  List<HourlyPoint> hourlyActivity,
  List<RecentSession> recentSessions,
  long pendingAlerts
) {
  /** 统计卡：value 为当前值，growth 为环比变化（增长百分比）；上期为 0 没有可比基数时为 null。 */
  public record StatCard(double value, Double growth) {}

  /** 趋势图上的一个点：date 为 yyyy-MM-dd，label 为图上展示的 MM/dd。 */
  public record TrendPoint(String date, String label, long count) {}

  /** 全站情绪光谱环形图分片 */
  public record MoodSlice(String code, String label, long count, int percentage) {}

  /** 24 小时咨询活跃分布点 */
  public record HourlyPoint(int hour, String label, long count) {}

  /** 最新实时会话动态 */
  public record RecentSession(
    Long conversationId,
    String username,
    String title,
    int messageCount,
    String status,
    LocalDateTime updatedAt
  ) {}
}
