package com.xinqing.ai.chat.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotNull;

/** 重新生成：只需要指明是哪个会话。 */
public record ChatRegenerateRequest(
  @JsonAlias({ "sessionId", "conversationId" })
  @NotNull(message = "会话标识不能为空")
  Long sessionId
) {}
