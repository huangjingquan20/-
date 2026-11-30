package com.xinqing.ai.mood.service;

import com.xinqing.ai.mood.dto.CreateMoodRequest;
import com.xinqing.ai.mood.dto.MoodOverviewResponse;
import com.xinqing.ai.mood.mapper.MoodMapper;
import com.xinqing.ai.mood.model.MoodLog;
import com.xinqing.ai.security.SensitiveDataCipher;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MoodService {

  private static final DateTimeFormatter DATE_KEY = DateTimeFormatter.ofPattern("yyyy-MM-dd");
  private static final DateTimeFormatter SHORT_LABEL = DateTimeFormatter.ofPattern("M/d");

  private static final Map<String, String> MOOD_LABELS = Map.of(
    "sunny", "心晴朗朗",
    "calm", "林间平和",
    "cloudy", "多云思绪",
    "anxious", "微风紧绷",
    "rainy", "阵雨低落",
    "tired", "疲惫电量低"
  );

  // 将不同情绪映射为 1~100 的心灵晴朗指数，便于绘制直观的 14 天情绪波动曲线
  private static final Map<String, Integer> MOOD_ENERGY_BASE = Map.of(
    "sunny", 92,
    "calm", 78,
    "cloudy", 58,
    "tired", 42,
    "anxious", 36,
    "rainy", 28
  );

  private final MoodMapper moodMapper;
  private final SensitiveDataCipher sensitiveDataCipher;

  public MoodService(MoodMapper moodMapper, SensitiveDataCipher sensitiveDataCipher) {
    this.moodMapper = moodMapper;
    this.sensitiveDataCipher = sensitiveDataCipher;
  }

  @Transactional
  public MoodLog recordMood(Long userId, CreateMoodRequest request) {
    String code = normalizeCode(request.moodCode());
    String label =
      (request.moodLabel() != null && !request.moodLabel().isBlank())
        ? request.moodLabel().trim()
        : MOOD_LABELS.getOrDefault(code, "林间平和");
    int intensity = request.intensity() == null ? 3 : Math.max(1, Math.min(5, request.intensity()));
    String plainNote = request.note() == null ? "" : request.note().trim();

    MoodLog record = new MoodLog();
    record.setUserId(userId);
    record.setMoodCode(code);
    record.setMoodLabel(label);
    record.setIntensity(intensity);
    record.setTags(request.tags() == null ? "" : request.tags().trim());
    // 私人心情随笔使用 AES-256-GCM 加密后落库
    record.setNote(plainNote.isEmpty() ? "" : sensitiveDataCipher.encrypt(plainNote));
    moodMapper.insert(record);
    record.setNote(plainNote);
    record.setCreatedAt(LocalDateTime.now());
    return record;
  }

  @Transactional(readOnly = true)
  public MoodOverviewResponse getOverview(Long userId, int requestedDays) {
    int days = Math.max(7, Math.min(30, requestedDays <= 0 ? 14 : requestedDays));
    LocalDate today = LocalDate.now();
    LocalDate startDate = today.minusDays(days - 1L);

    List<MoodLog> recent = moodMapper.findRecentByUser(userId, startDate.atStartOfDay());
    for (MoodLog item : recent) {
      if (item.getNote() != null && !item.getNote().isEmpty()) {
        item.setNote(sensitiveDataCipher.decrypt(item.getNote()));
      }
    }
    List<MoodLog> latest = moodMapper.findLatestByUser(userId);
    int totalCount = moodMapper.countByUser(userId);

    int streakDays = calculateStreakDays(latest, today);

    // 统计情绪分布
    Map<String, Integer> counts = new LinkedHashMap<>();
    for (String key : List.of("sunny", "calm", "cloudy", "anxious", "tired", "rainy")) {
      counts.put(key, 0);
    }
    for (MoodLog log : recent) {
      String code = normalizeCode(log.getMoodCode());
      counts.put(code, counts.getOrDefault(code, 0) + 1);
    }

    int recentTotal = recent.size();
    List<MoodOverviewResponse.MoodStatItem> distribution = counts
      .entrySet()
      .stream()
      .filter(e -> e.getValue() > 0)
      .sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder()))
      .map(e ->
        new MoodOverviewResponse.MoodStatItem(
          e.getKey(),
          MOOD_LABELS.getOrDefault(e.getKey(), e.getKey()),
          e.getValue(),
          recentTotal == 0 ? 0 : (int) Math.round((e.getValue() * 100.0) / recentTotal)
        )
      )
      .toList();

    String dominantCode = distribution.isEmpty() ? "calm" : distribution.get(0).code();
    String dominantLabel = distribution.isEmpty() ? "尚未记录" : distribution.get(0).label();

    // 按日期聚合每日晴朗指数
    Map<LocalDate, List<MoodLog>> byDate = new HashMap<>();
    for (MoodLog log : recent) {
      if (log.getCreatedAt() == null) continue;
      LocalDate date = log.getCreatedAt().toLocalDate();
      byDate.computeIfAbsent(date, k -> new ArrayList<>()).add(log);
    }

    List<MoodOverviewResponse.DailyMoodPoint> trend = new ArrayList<>();
    double energySum = 0;
    int energyDays = 0;
    for (int i = 0; i < days; i++) {
      LocalDate d = startDate.plusDays(i);
      List<MoodLog> dayLogs = byDate.getOrDefault(d, List.of());
      if (dayLogs.isEmpty()) {
        trend.add(
          new MoodOverviewResponse.DailyMoodPoint(
            DATE_KEY.format(d),
            SHORT_LABEL.format(d),
            "",
            "未记录",
            0,
            0
          )
        );
      } else {
        MoodLog latestOfDay = dayLogs.get(0);
        int avgScore = (int) Math.round(
          dayLogs.stream().mapToInt(this::computeEnergy).average().orElse(60)
        );
        energySum += avgScore;
        energyDays++;
        trend.add(
          new MoodOverviewResponse.DailyMoodPoint(
            DATE_KEY.format(d),
            SHORT_LABEL.format(d),
            normalizeCode(latestOfDay.getMoodCode()),
            latestOfDay.getMoodLabel(),
            avgScore,
            dayLogs.size()
          )
        );
      }
    }

    double averageEnergy = energyDays == 0 ? 0.0 : Math.round((energySum / energyDays) * 10.0) / 10.0;

    return new MoodOverviewResponse(
      recent,
      totalCount,
      streakDays,
      dominantCode,
      dominantLabel,
      averageEnergy,
      distribution,
      trend
    );
  }

  @Transactional
  public void deleteMood(Long userId, Long id) {
    int deleted = moodMapper.deleteOwned(id, userId);
    if (deleted == 0) {
      throw new IllegalArgumentException("情绪记录不存在或无权删除");
    }
  }

  private int computeEnergy(MoodLog log) {
    String code = normalizeCode(log.getMoodCode());
    int base = MOOD_ENERGY_BASE.getOrDefault(code, 60);
    int intensity = log.getIntensity() == null ? 3 : log.getIntensity();
    // 积极情绪强度越高晴朗值越高；低落/焦虑强度越高晴朗值略低
    int delta = switch (code) {
      case "sunny", "calm" -> (intensity - 3) * 4;
      default -> -(intensity - 3) * 4;
    };
    return Math.max(12, Math.min(100, base + delta));
  }

  private int calculateStreakDays(List<MoodLog> logs, LocalDate today) {
    if (logs.isEmpty()) return 0;
    Set<LocalDate> dates = logs
      .stream()
      .filter(l -> l.getCreatedAt() != null)
      .map(l -> l.getCreatedAt().toLocalDate())
      .collect(Collectors.toSet());
    LocalDate cursor = dates.contains(today) ? today : today.minusDays(1);
    int streak = 0;
    while (dates.contains(cursor)) {
      streak++;
      cursor = cursor.minusDays(1);
    }
    return streak;
  }

  private String normalizeCode(String code) {
    if (code == null) return "calm";
    String lower = code.trim().toLowerCase();
    return MOOD_LABELS.containsKey(lower) ? lower : "calm";
  }
}
