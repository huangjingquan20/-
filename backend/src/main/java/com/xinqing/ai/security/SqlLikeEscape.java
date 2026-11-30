package com.xinqing.ai.security;

/**
 * MyBatis LIKE 模糊查询通配符转义工具：
 * 配合 SQL 中的 ESCAPE '\\'，防止用户输入 % / _ / \ 触发通配符放大或慢查询。
 */
public final class SqlLikeEscape {

  private static final int MAX_KEYWORD_LENGTH = 80;

  private SqlLikeEscape() {}

  public static String escape(String rawKeyword) {
    if (rawKeyword == null) {
      return null;
    }
    String trimmed = rawKeyword.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    if (trimmed.length() > MAX_KEYWORD_LENGTH) {
      trimmed = trimmed.substring(0, MAX_KEYWORD_LENGTH);
    }
    return trimmed
      .replace("\\", "\\\\")
      .replace("%", "\\%")
      .replace("_", "\\_");
  }
}
