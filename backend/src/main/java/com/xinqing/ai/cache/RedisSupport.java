package com.xinqing.ai.cache;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * 统一的 Redis 访问与优雅降级封装层：
 * 1. Redis 正常时执行高速读写并累计命中/未命中统计；
 * 2. Redis 断开或未启动时，自动进入短暂冷却期（15 秒内 0ms 快速降级，不拖慢业务接口），
 *    冷却结束后自动探测恢复，无需重启后端服务。
 */
@Component
public class RedisSupport {

  private static final Logger log = LoggerFactory.getLogger(RedisSupport.class);
  private static final Duration DEGRADED_COOLDOWN = Duration.ofSeconds(15);

  private final StringRedisTemplate redisTemplate;
  private final ObjectMapper objectMapper;
  private final boolean enabled;

  private final AtomicReference<Instant> degradedUntil = new AtomicReference<>(Instant.EPOCH);
  private final AtomicLong cacheHits = new AtomicLong(0);
  private final AtomicLong cacheMisses = new AtomicLong(0);
  private final AtomicLong fallbackCount = new AtomicLong(0);

  @Autowired
  public RedisSupport(
    ObjectProvider<StringRedisTemplate> redisTemplateProvider,
    ObjectMapper objectMapper,
    @Value("${app.redis.enabled:true}") boolean enabled
  ) {
    this(redisTemplateProvider.getIfAvailable(), objectMapper, enabled);
  }

  /** 便于单元测试直接构造（可传 null 模拟无 Redis 降级环境）。 */
  public RedisSupport(
    StringRedisTemplate redisTemplate,
    ObjectMapper objectMapper,
    boolean enabled
  ) {
    this.redisTemplate = redisTemplate;
    this.objectMapper = objectMapper;
    this.enabled = enabled;
  }

  public record RedisStatusSnapshot(
    String mode,
    boolean connected,
    Long latencyMs,
    String redisVersion,
    long appKeyCount,
    long cacheHits,
    long cacheMisses,
    double hitRate,
    long fallbackCount,
    String message
  ) {}

  /** 当前是否可尝试访问 Redis（已开启、模板存在且不在故障冷却期内）。 */
  public boolean isUsable() {
    if (!enabled || redisTemplate == null) {
      return false;
    }
    return !Instant.now().isBefore(degradedUntil.get());
  }

  public Optional<String> getString(String key) {
    if (!isUsable()) {
      fallbackCount.incrementAndGet();
      return Optional.empty();
    }
    try {
      String value = redisTemplate.opsForValue().get(key);
      if (value != null) {
        cacheHits.incrementAndGet();
        return Optional.of(value);
      }
      cacheMisses.incrementAndGet();
      return Optional.empty();
    } catch (Exception ex) {
      markDegraded("GET " + key, ex);
      return Optional.empty();
    }
  }

  public boolean setString(String key, String value, Duration ttl) {
    if (!isUsable()) {
      fallbackCount.incrementAndGet();
      return false;
    }
    try {
      if (ttl != null && !ttl.isZero() && !ttl.isNegative()) {
        redisTemplate.opsForValue().set(key, value, ttl);
      } else {
        redisTemplate.opsForValue().set(key, value);
      }
      return true;
    } catch (Exception ex) {
      markDegraded("SET " + key, ex);
      return false;
    }
  }

  public <T> Optional<T> getJson(String key, TypeReference<T> typeReference) {
    Optional<String> raw = getString(key);
    if (raw.isEmpty()) {
      return Optional.empty();
    }
    try {
      return Optional.ofNullable(objectMapper.readValue(raw.get(), typeReference));
    } catch (Exception ex) {
      log.warn("反序列化 Redis 缓存失败 key={}，将删除脏缓存并回源：{}", key, ex.getMessage());
      delete(key);
      return Optional.empty();
    }
  }

  public <T> Optional<T> getJson(String key, Class<T> clazz) {
    Optional<String> raw = getString(key);
    if (raw.isEmpty()) {
      return Optional.empty();
    }
    try {
      return Optional.ofNullable(objectMapper.readValue(raw.get(), clazz));
    } catch (Exception ex) {
      log.warn("反序列化 Redis 缓存失败 key={}，将删除脏缓存并回源：{}", key, ex.getMessage());
      delete(key);
      return Optional.empty();
    }
  }

  public void setJson(String key, Object value, Duration ttl) {
    if (value == null || !isUsable()) {
      return;
    }
    try {
      String json = objectMapper.writeValueAsString(value);
      setString(key, json, ttl);
    } catch (Exception ex) {
      log.warn("序列化 Redis 缓存失败 key={}：{}", key, ex.getMessage());
    }
  }

  /**
   * 判断 key 是否存在：
   * 返回 TRUE/FALSE 表示 Redis 正常作答；返回 null 表示 Redis 不可用，调用方应走降级逻辑。
   */
  public Boolean hasKey(String key) {
    if (!isUsable()) {
      fallbackCount.incrementAndGet();
      return null;
    }
    try {
      Boolean exists = redisTemplate.hasKey(key);
      if (Boolean.TRUE.equals(exists)) {
        cacheHits.incrementAndGet();
      } else {
        cacheMisses.incrementAndGet();
      }
      return Boolean.TRUE.equals(exists);
    } catch (Exception ex) {
      markDegraded("EXISTS " + key, ex);
      return null;
    }
  }

  public void delete(String... keys) {
    if (keys == null || keys.length == 0 || !isUsable()) {
      return;
    }
    try {
      redisTemplate.delete(List.of(keys));
    } catch (Exception ex) {
      markDegraded("DEL", ex);
    }
  }

  public boolean addToSet(String key, String member, Duration ttl) {
    if (!isUsable()) {
      return false;
    }
    try {
      redisTemplate.opsForSet().add(key, member);
      if (ttl != null && !ttl.isZero() && !ttl.isNegative()) {
        redisTemplate.expire(key, ttl);
      }
      return true;
    } catch (Exception ex) {
      markDegraded("SADD " + key, ex);
      return false;
    }
  }

  public void removeFromSet(String key, String member) {
    if (!isUsable()) {
      return;
    }
    try {
      redisTemplate.opsForSet().remove(key, member);
    } catch (Exception ex) {
      markDegraded("SREM " + key, ex);
    }
  }

  public Set<String> getSetMembers(String key) {
    if (!isUsable()) {
      return Collections.emptySet();
    }
    try {
      Set<String> members = redisTemplate.opsForSet().members(key);
      return members == null ? Collections.emptySet() : members;
    } catch (Exception ex) {
      markDegraded("SMEMBERS " + key, ex);
      return Collections.emptySet();
    }
  }

  /** 返回当前剩余过期秒数；Redis 不可用时返回 null。 */
  public Long getTtlSeconds(String key) {
    if (!isUsable()) {
      return null;
    }
    try {
      return redisTemplate.getExpire(key, TimeUnit.SECONDS);
    } catch (Exception ex) {
      markDegraded("TTL " + key, ex);
      return null;
    }
  }

  /** 执行返回单个 Long 的 Lua 脚本；Redis 不可用时返回 null。 */
  public Long executeLuaLong(DefaultRedisScript<Long> script, List<String> keys, String... args) {
    if (!isUsable()) {
      fallbackCount.incrementAndGet();
      return null;
    }
    try {
      return redisTemplate.execute(script, keys, (Object[]) args);
    } catch (Exception ex) {
      markDegraded("EVAL", ex);
      return null;
    }
  }

  /** 安全清理业务缓存（仅删除知识库与中台大盘缓存，不动登录 Token 与限流键）。 */
  public long flushBusinessCaches() {
    long deleted = 0L;
    deleted += deleteByPattern(RedisKeys.KB_PATTERN);
    deleted += deleteByPattern(RedisKeys.ADMIN_PATTERN);
    return deleted;
  }

  /** 按业务域精准清理缓存，严禁直接清理认证会话域（auth）。 */
  public long flushDomain(String rawDomain) {
    String domain = rawDomain == null ? "" : rawDomain.trim().toLowerCase();
    return switch (domain) {
      case "kb" -> deleteByPattern(RedisKeys.KB_PATTERN);
      case "admin" -> deleteByPattern(RedisKeys.ADMIN_PATTERN);
      case "business", "all" -> flushBusinessCaches();
      default -> throw new IllegalArgumentException("不支持或禁止清空的缓存域：" + rawDomain);
    };
  }

  /** 非阻塞扫描指定前缀的 Key 列表（用于管理端监控与脱敏浏览器）。 */
  public List<String> listKeysByPattern(String pattern, int maxCount) {
    if (!isUsable()) {
      return Collections.emptyList();
    }
    try {
      List<String> keys = scanKeys(pattern);
      keys.sort(String::compareTo);
      if (maxCount > 0 && keys.size() > maxCount) {
        return keys.subList(0, maxCount);
      }
      return keys;
    } catch (Exception ex) {
      markDegraded("SCAN " + pattern, ex);
      return Collections.emptyList();
    }
  }

  /** 读取 Key 的数据类型，不计入业务缓存命中统计。 */
  public String getKeyType(String key) {
    if (!isUsable()) {
      return "none";
    }
    try {
      var type = redisTemplate.type(key);
      return type == null ? "none" : type.code();
    } catch (Exception ex) {
      markDegraded("TYPE " + key, ex);
      return "none";
    }
  }

  /** 运维监控只读取值：不计入业务缓存命中/未命中统计。 */
  public Optional<String> peekString(String key) {
    if (!isUsable()) {
      return Optional.empty();
    }
    try {
      return Optional.ofNullable(redisTemplate.opsForValue().get(key));
    } catch (Exception ex) {
      markDegraded("PEEK " + key, ex);
      return Optional.empty();
    }
  }

  /** 运维监控只读集合基数：返回 Set 成员数量。 */
  public long getSetSize(String key) {
    if (!isUsable()) {
      return 0L;
    }
    try {
      Long size = redisTemplate.opsForSet().size(key);
      return size == null ? 0L : size;
    } catch (Exception ex) {
      markDegraded("SCARD " + key, ex);
      return 0L;
    }
  }

  /** 读取 Redis INFO 指定分区（如 memory / server），云端受限时安全返回空 Properties。 */
  public Properties readInfoSection(String section) {
    if (!isUsable()) {
      return new Properties();
    }
    try {
      Properties info = redisTemplate.execute((RedisCallback<Properties>) connection ->
        connection.serverCommands().info(section)
      );
      return info == null ? new Properties() : info;
    } catch (Exception ignored) {
      return new Properties();
    }
  }

  /** 使用 SCAN 非阻塞扫描删除指定前缀的 Key，避免 KEYS 命令阻塞单线程事件循环。 */
  public long deleteByPattern(String pattern) {
    if (!isUsable()) {
      return 0L;
    }
    try {
      List<String> matched = scanKeys(pattern);
      if (matched.isEmpty()) {
        return 0L;
      }
      Long count = redisTemplate.delete(matched);
      return count == null ? 0L : count;
    } catch (Exception ex) {
      markDegraded("SCAN/DEL " + pattern, ex);
      return 0L;
    }
  }

  /** 主动探测 Redis 连接状态（绕过冷却期，管理端点击刷新可立即感知恢复）。 */
  public RedisStatusSnapshot probeStatus() {
    long hits = cacheHits.get();
    long misses = cacheMisses.get();
    long total = hits + misses;
    double hitRate = total == 0 ? 0.0 : Math.round((hits * 1000.0) / total) / 10.0;
    long fallbacks = fallbackCount.get();

    if (!enabled || redisTemplate == null) {
      return new RedisStatusSnapshot(
        "DISABLED",
        false,
        null,
        null,
        0L,
        hits,
        misses,
        hitRate,
        fallbacks,
        "Redis 开关已关闭，当前运行在 MySQL / 本地内存模式"
      );
    }

    long startNanos = System.nanoTime();
    try {
      String pong = redisTemplate.execute((RedisCallback<String>) connection -> connection.ping());
      long latencyMs = Math.max(1L, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos));
      if (!"PONG".equalsIgnoreCase(pong)) {
        throw new IllegalStateException("PING 返回异常：" + pong);
      }
      // 探测成功，立即解除降级冷却
      degradedUntil.set(Instant.EPOCH);

      String version = readRedisVersion();
      long appKeyCount = scanKeys(RedisKeys.APP_PATTERN).size();
      return new RedisStatusSnapshot(
        "ONLINE",
        true,
        latencyMs,
        version,
        appKeyCount,
        hits,
        misses,
        hitRate,
        fallbacks,
        "Redis 加速运行中（Token 鉴权、知识库缓存、大盘与限流已接管）"
      );
    } catch (Exception ex) {
      markDegraded("PING", ex);
      return new RedisStatusSnapshot(
        "DEGRADED",
        false,
        null,
        null,
        0L,
        hits,
        misses,
        hitRate,
        fallbacks,
        "Redis 暂未连接，已自动优雅降级至 MySQL / 本地内存（启动 docker compose up -d redis 后自动恢复）"
      );
    }
  }

  private List<String> scanKeys(String pattern) {
    List<String> keys = new ArrayList<>();
    redisTemplate.execute((RedisCallback<Void>) connection -> {
      ScanOptions options = ScanOptions.scanOptions().match(pattern).count(200).build();
      try (Cursor<byte[]> cursor = connection.keyCommands().scan(options)) {
        while (cursor.hasNext()) {
          keys.add(new String(cursor.next(), java.nio.charset.StandardCharsets.UTF_8));
        }
      }
      return null;
    });
    return keys;
  }

  private String readRedisVersion() {
    try {
      Properties info = redisTemplate.execute((RedisCallback<Properties>) connection ->
        connection.serverCommands().info("server")
      );
      if (info != null) {
        return info.getProperty("redis_version", "7.x");
      }
    } catch (Exception ignored) {
      // 部分受限云端 Redis 可能禁用 INFO 命令
    }
    return "Redis";
  }

  private void markDegraded(String operation, Exception ex) {
    fallbackCount.incrementAndGet();
    Instant now = Instant.now();
    Instant previous = degradedUntil.getAndSet(now.plus(DEGRADED_COOLDOWN));
    if (!now.isBefore(previous)) {
      log.warn(
        "Redis 操作 [{}] 失败，已自动优雅降级 {} 秒（期间将回退 MySQL/本地内存）：{}",
        operation,
        DEGRADED_COOLDOWN.toSeconds(),
        ex.getMessage()
      );
    }
  }
}
