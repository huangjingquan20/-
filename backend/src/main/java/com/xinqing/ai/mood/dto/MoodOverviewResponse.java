package com.xinqing.ai.mood.dto;

import com.xinqing.ai.mood.model.MoodLog;
import java.util.List;

public record MoodOverviewResponse(
  List<MoodLog> records,
  int totalCount,
  int streakDays,
  String dominantMoodCode,
  String dominantMoodLabel,
  double averageEnergy,
  List<MoodStatItem> distribution,
  List<DailyMoodPoint> dailyTrend
) {
  public record MoodStatItem(String code, String label, int count, int percentage) {}

  public record DailyMoodPoint(
    String date,
    String label,
    String moodCode,
    String moodLabel,
    int energyScore,
    int count
  ) {}
}
