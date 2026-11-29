package com.xinqing.ai.chat.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 重新生成：指明会话及可选的陪伴模式。 */
public record ChatRegenerateRequest(
  @JsonAlias({ "sessionId", "conversationId" })
  @NotNull(message = "会话标识不能为空")
  Long sessionId,
  @Size(max = 32, message = "陪伴模式参数过长")
  String mode
) {}
