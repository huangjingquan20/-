package com.xinqing.ai.chat.dto;

import java.time.LocalDateTime;

public record ConversationMessageResponse(
  Long id,
  String role,
  String content,
  LocalDateTime createdAt
) {}
