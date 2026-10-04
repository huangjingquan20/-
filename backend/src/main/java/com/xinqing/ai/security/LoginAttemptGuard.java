package com.xinqing.ai.security;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** 登录失败次数限制：同一账号在时间窗口内连续失败过多时先拒绝，避免被暴力猜密码。 */
@Component
public class LoginAttemptGuard {

  private static final int MAX_FAILURES = 5;
  private static final Duration WINDOW = Duration.ofMinutes(15);

  private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

  public void requireAllowed(String username) {
    String key = key(username);
    Attempt attempt = attempts.get(key);
    if (attempt == null) {
      return;
    }
    if (attempt.isExpired()) {
      attempts.remove(key);
      return;
    }
    if (attempt.failures() >= MAX_FAILURES) {
      throw new TooManyAttemptsException(
        "登录失败次数过多，请 " + attempt.remainingMinutes() + " 分钟后再试"
      );
    }
  }

  public void recordFailure(String username) {
    attempts.compute(
      key(username),
      (ignored, current) ->
        current == null || current.isExpired()
          ? new Attempt(1, Instant.now().plus(WINDOW))
          : new Attempt(current.failures() + 1, current.expiresAt())
    );
  }

  public void clear(String username) {
    attempts.remove(key(username));
  }

  private String key(String username) {
    return username == null ? "" : username.trim().toLowerCase();
  }

  private record Attempt(int failures, Instant expiresAt) {
    boolean isExpired() {
      return Instant.now().isAfter(expiresAt);
    }

    long remainingMinutes() {
      return Math.max(1, Duration.between(Instant.now(), expiresAt).toMinutes() + 1);
    }
  }
}
