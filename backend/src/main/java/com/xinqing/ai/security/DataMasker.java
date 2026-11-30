package com.xinqing.ai.security;

import jakarta.servlet.http.HttpServletRequest;

/** 敏感信息展示脱敏与客户端 IP 提取工具。 */
public final class DataMasker {

  private DataMasker() {}

  /** 手机号脱敏：13812348888 -> 138****8888。 */
  public static String maskPhone(String raw) {
    if (raw == null || raw.isBlank()) {
      return "";
    }
    String phone = raw.trim();
    if (phone.length() >= 7) {
      return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
    if (phone.length() >= 3) {
      return phone.charAt(0) + "****" + phone.charAt(phone.length() - 1);
    }
    return "****";
  }

  /** 邮箱脱敏：alice@xinqing.ai -> a***@xinqing.ai。 */
  public static String maskEmail(String raw) {
    if (raw == null || raw.isBlank()) {
      return "";
    }
    String email = raw.trim();
    int at = email.indexOf('@');
    if (at <= 0) {
      return "***";
    }
    String local = email.substring(0, at);
    String domain = email.substring(at);
    if (local.length() == 1) {
      return local + "***" + domain;
    }
    return local.substring(0, Math.min(2, local.length())) + "***" + domain;
  }

  /** 安全提取客户端 IP（仅取首个 X-Forwarded-For 节点并限制长度，防止伪造超长头）。 */
  public static String extractClientIp(HttpServletRequest request) {
    if (request == null) {
      return "unknown";
    }
    String forwarded = request.getHeader("X-Forwarded-For");
    String candidate = (forwarded != null && !forwarded.isBlank())
      ? forwarded.split(",")[0].trim()
      : request.getRemoteAddr();
    if (candidate == null || candidate.isBlank()) {
      return "unknown";
    }
    return candidate.length() > 45 ? candidate.substring(0, 45) : candidate;
  }
}
