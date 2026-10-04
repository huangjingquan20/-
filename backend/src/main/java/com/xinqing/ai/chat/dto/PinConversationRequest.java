package com.xinqing.ai.chat.dto;

import jakarta.validation.constraints.NotNull;

public record PinConversationRequest(@NotNull(message = "缺少置顶状态") Boolean pinned) {}
