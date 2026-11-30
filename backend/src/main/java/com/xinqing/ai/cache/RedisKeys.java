package com.xinqing.ai.cache;

/** 统一管理「心晴助手」所有 Redis Key 命名空间，方便监控与按域精准清理。 */
public final class RedisKeys {

  public static final String APP_PATTERN = "xq:*";

  // 认证与安全域（清理业务缓存时绝不误删此域）
  public static final String AUTH_TOKEN_PREFIX = "xq:auth:token:";
  public static final String AUTH_USER_TOKENS_PREFIX = "xq:auth:user-tokens:";
  public static final String AUTH_LOGIN_FAIL_PREFIX = "xq:auth:login-fail:";

  // 知识库业务缓存域
  public static final String KB_PATTERN = "xq:kb:*";
  public static final String KB_PUBLISHED_ARTICLES = "xq:kb:articles:published";
  public static final String KB_ARTICLE_PREFIX = "xq:kb:article:";
  public static final String KB_CATEGORY_TREE = "xq:kb:categories:tree";

  // 管理中台统计与预警缓存域
  public static final String ADMIN_PATTERN = "xq:admin:*";
  public static final String ADMIN_OVERVIEW = "xq:admin:overview";
  public static final String ADMIN_PENDING_ALERTS = "xq:admin:alerts:pending";

  // AI 对话与注册限流域
  public static final String RATE_LIMIT_CHAT_PREFIX = "xq:ratelimit:chat:";
  public static final String RATE_LIMIT_INSIGHT_PREFIX = "xq:ratelimit:insight:";
  public static final String RATE_LIMIT_REGISTER_PREFIX = "xq:ratelimit:register:";

  private RedisKeys() {}

  public static String authToken(String fingerprint) {
    return AUTH_TOKEN_PREFIX + fingerprint;
  }

  public static String authUserTokens(Long userId) {
    return AUTH_USER_TOKENS_PREFIX + userId;
  }

  public static String loginFail(String normalizedUsername) {
    return AUTH_LOGIN_FAIL_PREFIX + normalizedUsername;
  }

  public static String kbArticle(Long id) {
    return KB_ARTICLE_PREFIX + id;
  }

  public static String rateLimitChat(Long userId) {
    return RATE_LIMIT_CHAT_PREFIX + userId;
  }

  public static String rateLimitInsight(Long userId) {
    return RATE_LIMIT_INSIGHT_PREFIX + userId;
  }

  public static String rateLimitRegister(String clientIp) {
    return RATE_LIMIT_REGISTER_PREFIX + (clientIp == null ? "unknown" : clientIp.trim());
  }
}
