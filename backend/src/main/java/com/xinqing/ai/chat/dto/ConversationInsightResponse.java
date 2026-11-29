package com.xinqing.ai.chat.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 对话心灵复盘洞察胶囊：由 AI 提炼或兜底生成的结构化温暖总结。
 */
public record ConversationInsightResponse(
  Long conversationId,
  String moodCode,
  String moodLabel,
  List<String> keywords,
  String highlight,
  String gentleAction,
  String quote,
  LocalDateTime generatedAt
) {}
