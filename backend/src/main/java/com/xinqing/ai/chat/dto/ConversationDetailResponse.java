package com.xinqing.ai.chat.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ConversationDetailResponse(
  Long conversationId,
  String username,
  LocalDateTime startedAt,
  int messageCount,
  List<ConversationMessageResponse> messages
) {}
