package com.xinqing.ai.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
  @NotBlank(message = "用户名不能为空") String username,
  @NotBlank(message = "邮箱不能为空") @Email(message = "邮箱格式不正确") String email,
  String nickname,
  String phone,
  @NotBlank(message = "密码不能为空") @Size(min = 6, message = "密码长度不能少于6位") String password,
  @NotBlank(message = "确认密码不能为空") String confirmPassword
) {}
