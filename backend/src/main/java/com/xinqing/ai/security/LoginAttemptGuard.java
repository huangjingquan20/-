package com.xinqing.ai.security;

import com.xinqing.ai.cache.RedisKeys;
import com.xinqing.ai.cache.RedisSupport;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * 登录失败次数限制：同一账号在 15 分钟内连续失败 5 次后临时锁定，避免暴力猜密码。
 * - 优先使用 Redis 原子计数与自动 TTL（支持多实例共享、服务重启不丢失）；
 * - 当 Redis 不可用时自动优雅降级为有界本地内存计数。
 */
@Component
public class LoginAttemptGuard {

  private static final int MAX_FAILURES = 5;
  private static final Duration WINDOW = Duration.ofMinutes(15);
  private static final int LOCAL_MAX_ENTRIES = 2000;

  private static final DefaultRedisScript<Long> RECORD_FAILURE_SCRIPT = createRecordScript();

  private final RedisSupport redisSupport;
  private final Map<String, Attempt> localAttempts = new ConcurrentHashMap<>();

  @Autowired
  public LoginAttemptGuard(RedisSupport redisSupport) {
    this.redisSupport = redisSupport;
  }

  public void requireAllowed(String username) {
    String normalized = normalize(username);
    String redisKey = RedisKeys.loginFail(normalized);

    if (redisSupport != null && redisSupport.isUsable()) {
      Optional<String> rawCount = redisSupport.getString(redisKey);
      if (rawCount.isPresent()) {
        int count = parseIntSafe(rawCount.get());
        if (count >= MAX_FAILURES) {
          Long ttlSeconds = redisSupport.getTtlSeconds(redisKey);
          long minutes = ttlSeconds != null && ttlSeconds > 0
            ? Math.max(1L, (ttlSeconds + 59) / 60)
            : WINDOW.toMinutes();
          throw new TooManyAttemptsException(
            "登录失败次数过多，请 " + minutes + " 分钟后再试"
          );
        }
        return;
      }
      // 如果 Redis 刚在 getString 时触发降级，继续检查本地内存兜底；否则表示确无失败记录
      if (redisSupport.isUsable()) {
        return;
      }
    }

    // 降级模式：检查有界本地内存记录
    Attempt attempt = localAttempts.get(normalized);
    if (attempt == null) {
      return;
    }
    if (attempt.isExpired()) {
      localAttempts.remove(normalized);
      return;
    }
    if (attempt.failures() >= MAX_FAILURES) {
      throw new TooManyAttemptsException(
        "登录失败次数过多，请 " + attempt.remainingMinutes() + " 分钟后再试"
      );
    }
  }

  public void recordFailure(String username) {
    String normalized = normalize(username);
    if (redisSupport != null) {
      Long count = redisSupport.executeLuaLong(
        RECORD_FAILURE_SCRIPT,
        List.of(RedisKeys.loginFail(normalized)),
        String.valueOf(WINDOW.toSeconds())
      );
      if (count != null) {
        return;
      }
    }

    // 降级写入有界本地内存
    if (localAttempts.size() > LOCAL_MAX_ENTRIES) {
      localAttempts.entrySet().removeIf(entry -> entry.getValue().isExpired());
    }
    localAttempts.compute(
      normalized,
      (ignored, current) ->
        current == null || current.isExpired()
          ? new Attempt(1, Instant.now().plus(WINDOW))
          : new Attempt(current.failures() + 1, current.expiresAt())
    );
  }

  public void clear(String username) {
    String normalized = normalize(username);
    localAttempts.remove(normalized);
    if (redisSupport != null) {
      redisSupport.delete(RedisKeys.loginFail(normalized));
    }
  }

  public int maxFailures() {
    return MAX_FAILURES;
  }

  /** 返回本地内存兜底中尚未过期的失败记录，供降级模式下管理端查看与解锁。 */
  public List<LocalFailureSnapshot> listLocalFailures() {
    List<LocalFailureSnapshot> list = new ArrayList<>();
    Instant now = Instant.now();
    for (Map.Entry<String, Attempt> entry : localAttempts.entrySet()) {
      Attempt attempt = entry.getValue();
      if (attempt != null && !attempt.isExpired()) {
        long ttl = Math.max(1L, Duration.between(now, attempt.expiresAt()).toSeconds());
        list.add(
          new LocalFailureSnapshot(
            entry.getKey(),
            attempt.failures(),
            attempt.failures() >= MAX_FAILURES,
            ttl
          )
        );
      }
    }
    return list;
  }

  public record LocalFailureSnapshot(
    String username,
    int failures,
    boolean locked,
    long ttlSeconds
  ) {}

  private String normalize(String username) {
    return username == null ? "" : username.trim().toLowerCase();
  }

  private int parseIntSafe(String raw) {
    try {
      return Integer.parseInt(raw.trim());
    } catch (NumberFormatException ignored) {
      return 0;
    }
  }

  private static DefaultRedisScript<Long> createRecordScript() {
    DefaultRedisScript<Long> script = new DefaultRedisScript<>();
    script.setResultType(Long.class);
    script.setScriptText(
      """
      local current = redis.call('INCR', KEYS[1])
      if current == 1 then
        redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1]))
      end
      return current
      """
    );
    return script;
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
