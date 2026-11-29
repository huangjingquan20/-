package com.xinqing.ai.chat.dto;

import com.xinqing.ai.chat.service.ChatService;
import java.time.LocalDateTime;
import java.util.List;

public record ConversationMessageResponse(
  Long id,
  String role,
  String content,
  LocalDateTime createdAt,
  List<ChatService.RelatedArticle> references
) {
  public ConversationMessageResponse(Long id, String role, String content, LocalDateTime createdAt) {
    this(id, role, content, createdAt, List.of());
  }
}
