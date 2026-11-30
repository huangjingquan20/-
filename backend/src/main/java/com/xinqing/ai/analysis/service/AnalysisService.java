package com.xinqing.ai.analysis.service;

import com.xinqing.ai.analysis.dto.AnalysisOverviewResponse;
import com.xinqing.ai.analysis.dto.AnalysisOverviewResponse.HourlyPoint;
import com.xinqing.ai.analysis.dto.AnalysisOverviewResponse.MoodSlice;
import com.xinqing.ai.analysis.dto.AnalysisOverviewResponse.RecentSession;
import com.xinqing.ai.analysis.dto.AnalysisOverviewResponse.StatCard;
import com.xinqing.ai.analysis.dto.AnalysisOverviewResponse.TrendPoint;
import com.xinqing.ai.analysis.mapper.AnalysisMapper;
import com.xinqing.ai.cache.RedisKeys;
import com.xinqing.ai.cache.RedisSupport;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 管理端「数据分析」多维概览统计。 */
@Service
public class AnalysisService {

  private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);
  private static final Duration OVERVIEW_CACHE_TTL = Duration.ofSeconds(60);

  private static final int ACTIVE_WINDOW_DAYS = 30;
  private static final long TREND_7D = 7L;
  private static final long TREND_30D = 30L;
  private static final DateTimeFormatter DATE_LABEL = DateTimeFormatter.ofPattern("MM/dd");

  private static final Map<String, String> MOOD_LABELS = Map.of(
    "sunny", "心晴朗朗",
    "calm", "林间平和",
    "cloudy", "多云思绪",
    "anxious", "微风紧绷",
    "tired", "疲惫电量低",
    "rainy", "阵雨低落"
  );

  private final AnalysisMapper analysisMapper;
  private final RedisSupport redisSupport;

  public AnalysisService(AnalysisMapper analysisMapper) {
    this(analysisMapper, null);
  }

  @Autowired
  public AnalysisService(AnalysisMapper analysisMapper, RedisSupport redisSupport) {
    this.analysisMapper = analysisMapper;
    this.redisSupport = redisSupport;
  }

  @Transactional(readOnly = true)
  public AnalysisOverviewResponse overview() {
    if (redisSupport != null) {
      Optional<AnalysisOverviewResponse> cached = redisSupport.getJson(
        RedisKeys.ADMIN_OVERVIEW,
        AnalysisOverviewResponse.class
      );
      if (cached.isPresent()) {
        return cached.get();
      }
    }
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
    long prevDenom = usersOneMonthAgo > 0 ? usersOneMonthAgo : totalUsers;
    double previousActiveRate = round1(percent(previousActiveUsers, prevDenom));

    // 查询一次 30 天趋势，直接切片复用为近 7 天趋势，减少一次数据库查询
    List<TrendPoint> trend30d = trend(today, TREND_30D);
    List<TrendPoint> trend7d =
      trend30d.size() <= (int) TREND_7D
        ? trend30d
        : trend30d.subList(trend30d.size() - (int) TREND_7D, trend30d.size());

    AnalysisOverviewResponse response = new AnalysisOverviewResponse(
      new StatCard(totalUsers, growth(totalUsers, usersOneMonthAgo)),
      new StatCard(monthConversations, growth(monthConversations, lastMonthConversations)),
      new StatCard(publishedArticles, growth(publishedArticles, articlesOneMonthAgo)),
      new StatCard(activeRate, round1(activeRate - previousActiveRate)),
      trend7d,
      trend30d,
      moodDistribution(),
      hourlyActivity(),
      recentSessions(now),
      safePendingAlerts()
    );
    if (redisSupport != null) {
      redisSupport.setJson(RedisKeys.ADMIN_OVERVIEW, response, OVERVIEW_CACHE_TTL);
    }
    return response;
  }

  private List<MoodSlice> moodDistribution() {
    List<AnalysisMapper.MoodCountRow> rows;
    try {
      rows = analysisMapper.countMoodDistribution();
    } catch (Exception ex) {
      log.warn("统计全站情绪光谱失败：{}", ex.getMessage());
      return List.of();
    }
    long total = rows.stream().mapToLong(AnalysisMapper.MoodCountRow::getTotal).sum();
    if (total == 0) {
      return List.of();
    }
    return rows
      .stream()
      .map(r -> {
        String code = r.getCode() == null ? "calm" : r.getCode().toLowerCase();
        String label = MOOD_LABELS.getOrDefault(code, code);
        int pct = (int) Math.round((r.getTotal() * 100.0) / total);
        return new MoodSlice(code, label, r.getTotal(), pct);
      })
      .toList();
  }

  private List<HourlyPoint> hourlyActivity() {
    Map<Integer, Long> hourMap = new HashMap<>();
    for (AnalysisMapper.HourlyCountRow row : analysisMapper.countMessagesByHour()) {
      hourMap.put(row.getHourOfDay(), row.getTotal());
    }
    List<HourlyPoint> result = new ArrayList<>(24);
    for (int h = 0; h < 24; h++) {
      result.add(new HourlyPoint(h, String.format("%02d:00", h), hourMap.getOrDefault(h, 0L)));
    }
    return result;
  }

  private List<RecentSession> recentSessions(LocalDateTime now) {
    LocalDateTime activeSince = now.minusMinutes(30);
    return analysisMapper
      .findRecentSessions()
      .stream()
      .map(row -> {
        boolean isActive = row.getUpdatedAt() != null && !row.getUpdatedAt().isBefore(activeSince);
        return new RecentSession(
          row.getConversationId(),
          row.getUsername(),
          row.getTitle(),
          row.getMessageCount(),
          isActive ? "进行中" : "已完成",
          row.getUpdatedAt()
        );
      })
      .toList();
  }

  private long safePendingAlerts() {
    try {
      return analysisMapper.countPendingAlerts();
    } catch (Exception ignored) {
      return 0L;
    }
  }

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
