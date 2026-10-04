package com.xinqing.ai.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RenameConversationRequest(
  @NotBlank(message = "会话名称不能为空")
  @Size(max = 100, message = "会话名称不能超过100个字符")
  String name
) {}
