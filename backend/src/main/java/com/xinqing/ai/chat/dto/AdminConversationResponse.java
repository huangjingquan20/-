package com.xinqing.ai.chat.dto;

import java.time.LocalDateTime;

/**
 * 管理端会话列表项。
 *
 * @param durationMinutes 首条消息到最后一条消息的分钟数，消息不足两条时为 null
 * @param status          ACTIVE（最近仍有对话）/ CLOSED（已结束）
 */
public record AdminConversationResponse(
  Long conversationId,
  Long userId,
  String username,
  String title,
  int messageCount,
  Integer durationMinutes,
  LocalDateTime startedAt,
  LocalDateTime updatedAt,
  String status
) {}
