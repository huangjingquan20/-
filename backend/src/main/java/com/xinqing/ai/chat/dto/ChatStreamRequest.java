package com.xinqing.ai.chat.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatStreamRequest(
  @JsonAlias({ "sessionId", "conversationId" }) Long sessionId,
  @JsonAlias({ "userMessage", "message" })
  @NotBlank(message = "消息内容不能为空")
  @Size(max = 4000, message = "消息内容不能超过4000个字符")
  String userMessage,
  @Size(max = 32, message = "陪伴模式参数过长")
  String mode
) {}
