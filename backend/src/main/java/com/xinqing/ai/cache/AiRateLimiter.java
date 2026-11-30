package com.xinqing.ai.cache;

import com.xinqing.ai.security.TooManyAttemptsException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * AI 接口限流器（保护 DeepSeek API 额度）：
 * - 优先使用 Redis Lua 脚本执行原子 INCR + EXPIRE（单次 RTT，无并发竞态）；
 * - 当 Redis 不可用时自动优雅降级为有界本地内存窗口计数；
 * - 默认采用「宽松档」：流式对话 20 次/分钟、洞察胶囊 6 次/分钟，均可在 application.yml 调整。
 */
@Component
public class AiRateLimiter {

  private static final long WINDOW_SECONDS = 60L;
  private static final long REGISTER_WINDOW_SECONDS = 3600L;
  private static final long ENCODE_MULTIPLIER = 10000L;
  private static final int LOCAL_FALLBACK_MAX_KEYS = 2000;

  /**
   * 原子递增计数并返回打包值：current * 10000 + ttlSeconds（兼容 3600s 窗口，避免 List 反序列化问题）。
   */
  private static final DefaultRedisScript<Long> INCREMENT_WINDOW_SCRIPT = createScript();

  private final RedisSupport redisSupport;
  private final int chatPerMinute;
  private final int insightPerMinute;
  private final int registerPerHour;
  private final Map<String, LocalWindow> localFallback = new ConcurrentHashMap<>();

  @Autowired
  public AiRateLimiter(
    RedisSupport redisSupport,
    @Value("${app.rate-limit.chat-per-minute:20}") int chatPerMinute,
    @Value("${app.rate-limit.insight-per-minute:6}") int insightPerMinute,
    @Value("${app.rate-limit.register-per-hour:10}") int registerPerHour
  ) {
    this.redisSupport = redisSupport;
    this.chatPerMinute = Math.max(1, chatPerMinute);
    this.insightPerMinute = Math.max(1, insightPerMinute);
    this.registerPerHour = Math.max(1, registerPerHour);
  }

  /** 兼容旧单测 3 参构造。 */
  public AiRateLimiter(RedisSupport redisSupport, int chatPerMinute, int insightPerMinute) {
    this(redisSupport, chatPerMinute, insightPerMinute, 10);
  }

  public void checkChatLimit(Long userId) {
    if (userId == null) {
      return;
    }
    enforce(RedisKeys.rateLimitChat(userId), chatPerMinute, WINDOW_SECONDS, "对话", "每分钟");
  }

  public void checkInsightLimit(Long userId) {
    if (userId == null) {
      return;
    }
    enforce(RedisKeys.rateLimitInsight(userId), insightPerMinute, WINDOW_SECONDS, "心灵洞察生成", "每分钟");
  }

  /** 按客户端 IP 限制注册频率，防止脚本批量注册垃圾账号。 */
  public void checkRegisterLimit(String clientIp) {
    String ip = (clientIp == null || clientIp.isBlank()) ? "unknown" : clientIp.trim();
    enforce(
      RedisKeys.rateLimitRegister(ip),
      registerPerHour,
      REGISTER_WINDOW_SECONDS,
      "账号注册",
      "每小时"
    );
  }

  public int chatPerMinute() {
    return chatPerMinute;
  }

  public int insightPerMinute() {
    return insightPerMinute;
  }

  /** 管理员手工重置某用户在当前窗口的频控计数。 */
  public void resetLimit(String scope, Long userId) {
    if (userId == null) {
      throw new IllegalArgumentException("用户 ID 不能为空");
    }
    String key = switch (scope == null ? "" : scope.trim().toLowerCase()) {
      case "chat" -> RedisKeys.rateLimitChat(userId);
      case "insight" -> RedisKeys.rateLimitInsight(userId);
      default -> throw new IllegalArgumentException("不支持的限流域：" + scope);
    };
    localFallback.remove(key);
    redisSupport.delete(key);
  }

  /** 返回降级模式本地内存中活跃的限流窗口快照。 */
  public List<LocalRateSnapshot> listLocalBuckets() {
    List<LocalRateSnapshot> list = new ArrayList<>();
    Instant now = Instant.now();
    for (Map.Entry<String, LocalWindow> entry : localFallback.entrySet()) {
      LocalWindow window = entry.getValue();
      if (window == null || !now.isBefore(window.expiresAt())) {
        continue;
      }
      String key = entry.getKey();
      String scope;
      int limit;
      String rawUid;
      if (key.startsWith(RedisKeys.RATE_LIMIT_CHAT_PREFIX)) {
        scope = "chat";
        limit = chatPerMinute;
        rawUid = key.substring(RedisKeys.RATE_LIMIT_CHAT_PREFIX.length());
      } else if (key.startsWith(RedisKeys.RATE_LIMIT_INSIGHT_PREFIX)) {
        scope = "insight";
        limit = insightPerMinute;
        rawUid = key.substring(RedisKeys.RATE_LIMIT_INSIGHT_PREFIX.length());
      } else {
        continue;
      }
      long ttl = Math.max(1L, window.expiresAt().getEpochSecond() - now.getEpochSecond());
      list.add(new LocalRateSnapshot(scope, rawUid, window.count(), limit, window.count() >= limit, ttl));
    }
    return list;
  }

  public record LocalRateSnapshot(
    String scope,
    String userId,
    int count,
    int limit,
    boolean throttled,
    long ttlSeconds
  ) {}

  private void enforce(
    String key,
    int maxAllowed,
    long windowSeconds,
    String actionName,
    String periodLabel
  ) {
    Long encoded = redisSupport.executeLuaLong(
      INCREMENT_WINDOW_SCRIPT,
      List.of(key),
      String.valueOf(windowSeconds)
    );
    if (encoded != null && encoded > 0) {
      long count = encoded / ENCODE_MULTIPLIER;
      long retryAfter = Math.max(1L, encoded % ENCODE_MULTIPLIER);
      if (count > maxAllowed) {
        throw new TooManyAttemptsException(
          actionName
            + "请求过于频繁（"
            + periodLabel
            + "上限 "
            + maxAllowed
            + " 次），请 "
            + retryAfter
            + " 秒后再试"
        );
      }
      return;
    }

    // Redis 不可用时的有界本地内存兜底限流
    enforceLocalFallback(key, maxAllowed, windowSeconds, actionName, periodLabel);
  }

  private void enforceLocalFallback(
    String key,
    int maxAllowed,
    long windowSeconds,
    String actionName,
    String periodLabel
  ) {
    Instant now = Instant.now();
    if (localFallback.size() > LOCAL_FALLBACK_MAX_KEYS) {
      localFallback.entrySet().removeIf(entry -> !now.isBefore(entry.getValue().expiresAt()));
    }
    LocalWindow updated = localFallback.compute(key, (ignored, current) -> {
      if (current == null || !now.isBefore(current.expiresAt())) {
        return new LocalWindow(1, now.plusSeconds(windowSeconds));
      }
      return new LocalWindow(current.count() + 1, current.expiresAt());
    });
    if (updated.count() > maxAllowed) {
      long retryAfter = Math.max(
        1L,
        updated.expiresAt().getEpochSecond() - now.getEpochSecond()
      );
      throw new TooManyAttemptsException(
        actionName
          + "请求过于频繁（"
          + periodLabel
          + "上限 "
          + maxAllowed
          + " 次），请 "
          + retryAfter
          + " 秒后再试"
      );
    }
  }

  private static DefaultRedisScript<Long> createScript() {
    DefaultRedisScript<Long> script = new DefaultRedisScript<>();
    script.setResultType(Long.class);
    script.setScriptText(
      """
      local current = redis.call('INCR', KEYS[1])
      if current == 1 then
        redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1]))
      end
      local ttl = redis.call('TTL', KEYS[1])
      if ttl < 0 then
        redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1]))
        ttl = tonumber(ARGV[1])
      end
      return current * 10000 + math.max(ttl, 1)
      """
    );
    return script;
  }

  private record LocalWindow(int count, Instant expiresAt) {}
}
