package com.xinqing.ai.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
  @NotBlank(message = "用户名不能为空")
  @Pattern(
    regexp = "^[\\u4e00-\\u9fa5A-Za-z0-9_-]{3,32}$",
    message = "用户名需为 3~32 位中英文、数字、下划线或连字符"
  )
  String username,
  @NotBlank(message = "邮箱不能为空")
  @Email(message = "邮箱格式不正确")
  @Size(max = 128, message = "邮箱长度不能超过 128 位")
  String email,
  @Size(max = 32, message = "昵称不能超过 32 个字符")
  String nickname,
  @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
  String phone,
  @NotBlank(message = "密码不能为空")
  @Size(min = 8, max = 64, message = "密码长度需为 8~64 位")
  @Pattern(
    regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,64}$",
    message = "密码需至少包含字母和数字"
  )
  String password,
  @NotBlank(message = "确认密码不能为空")
  @Size(min = 8, max = 64, message = "确认密码长度需为 8~64 位")
  String confirmPassword
) {}
