package com.xinqing.ai.cache;

import com.xinqing.ai.security.LoginAttemptGuard;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 系统与缓存监控服务：聚合 Redis 引擎健康与内存水位、4 大业务域状态、
 * 脱敏 Key 实时浏览器，以及 MySQL / Redis / DeepSeek AI 引擎健康巡检。
 */
@Service
public class SystemMonitorService {

  private static final long DEFAULT_MAX_MEMORY_BYTES = 128L * 1024L * 1024L;
  private static final int MAX_BROWSE_KEYS = 80;
  private static final int PREVIEW_MAX_CHARS = 120;
  private static final String PLACEHOLDER_API_KEY = "sk-replace-with-your-own-key";

  private final RedisSupport redisSupport;
  private final LoginAttemptGuard loginAttemptGuard;
  private final AiRateLimiter aiRateLimiter;
  private final JdbcTemplate jdbcTemplate;
  private final String aiBaseUrl;
  private final String aiApiKey;
  private final String aiModel;

  public SystemMonitorService(
    RedisSupport redisSupport,
    LoginAttemptGuard loginAttemptGuard,
    AiRateLimiter aiRateLimiter,
    JdbcTemplate jdbcTemplate,
    @Value("${spring.ai.openai.base-url:https://api.deepseek.com}") String aiBaseUrl,
    @Value("${spring.ai.openai.api-key:}") String aiApiKey,
    @Value("${spring.ai.openai.chat.options.model:deepseek-chat}") String aiModel
  ) {
    this.redisSupport = redisSupport;
    this.loginAttemptGuard = loginAttemptGuard;
    this.aiRateLimiter = aiRateLimiter;
    this.jdbcTemplate = jdbcTemplate;
    this.aiBaseUrl = aiBaseUrl;
    this.aiApiKey = aiApiKey;
    this.aiModel = aiModel;
  }

  public record SystemMonitorResponse(
    EngineOverview engine,
    DomainBoards domains,
    List<MaskedKeyEntry> keys,
    List<DependencyHealth> dependencies
  ) {}

  public record EngineOverview(
    String mode,
    boolean connected,
    Long latencyMs,
    String redisVersion,
    Long uptimeSeconds,
    long usedMemoryBytes,
    String usedMemoryHuman,
    long maxMemoryBytes,
    String maxMemoryHuman,
    boolean maxMemoryConfigured,
    double memoryUsagePercent,
    long cacheHits,
    long cacheMisses,
    double hitRate,
    long fallbackCount,
    int totalAppKeys,
    String message
  ) {}

  public record DomainBoards(
    AuthDomainBoard auth,
    RateLimitDomainBoard rateLimit,
    CacheDomainBoard knowledge,
    CacheDomainBoard admin
  ) {}

  public record AuthDomainBoard(
    int keyCount,
    int activeTokenCount,
    int onlineUserCount,
    int maxFailures,
    List<LockedAccountItem> lockedAccounts
  ) {}

  public record LockedAccountItem(
    String username,
    int failures,
    int maxFailures,
    boolean locked,
    long ttlSeconds,
    String source
  ) {}

  public record RateLimitDomainBoard(
    int keyCount,
    int chatPerMinute,
    int insightPerMinute,
    List<RateLimitUserItem> activeUsers
  ) {}

  public record RateLimitUserItem(
    String scope,
    String scopeLabel,
    String userId,
    int count,
    int limit,
    boolean throttled,
    long ttlSeconds,
    String source
  ) {}

  public record CacheDomainBoard(
    String domain,
    String pattern,
    String label,
    String description,
    int keyCount
  ) {}

  public record MaskedKeyEntry(
    String displayKey,
    String domain,
    String domainLabel,
    String type,
    long ttlSeconds,
    String preview,
    int sizeBytes
  ) {}

  public record DependencyHealth(
    String id,
    String name,
    String status,
    Long latencyMs,
    String versionOrModel,
    String detail
  ) {}

  public SystemMonitorResponse getMonitorSnapshot(String domain, String keyword) {
    RedisSupport.RedisStatusSnapshot base = redisSupport.probeStatus();
    List<String> allAppKeys = base.connected()
      ? redisSupport.listKeysByPattern(RedisKeys.APP_PATTERN, 500)
      : List.of();

    EngineOverview engine = buildEngineOverview(base, allAppKeys.size());
    DomainBoards domains = buildDomainBoards(base.connected(), allAppKeys);
    List<MaskedKeyEntry> maskedKeys = inspectKeys(allAppKeys, domain, keyword);
    List<DependencyHealth> dependencies = checkDependencies(base);

    return new SystemMonitorResponse(engine, domains, maskedKeys, dependencies);
  }

  public List<MaskedKeyEntry> browseKeys(String domain, String keyword) {
    if (!redisSupport.isUsable()) {
      return List.of();
    }
    List<String> allAppKeys = redisSupport.listKeysByPattern(RedisKeys.APP_PATTERN, 500);
    return inspectKeys(allAppKeys, domain, keyword);
  }

  public void unlockAccount(String username) {
    if (username == null || username.isBlank()) {
      throw new IllegalArgumentException("用户名不能为空");
    }
    loginAttemptGuard.clear(username.trim());
  }

  public void resetRateLimit(String scope, Long userId) {
    aiRateLimiter.resetLimit(scope, userId);
  }

  public long flushDomain(String domain) {
    return redisSupport.flushDomain(domain);
  }

  // ==================== 内部聚合逻辑 ====================

  private EngineOverview buildEngineOverview(
    RedisSupport.RedisStatusSnapshot base,
    int totalAppKeys
  ) {
    long usedMem = 0L;
    String usedMemHuman = "0B";
    long maxMem = DEFAULT_MAX_MEMORY_BYTES;
    boolean maxConfigured = false;
    Long uptime = null;

    if (base.connected()) {
      Properties memInfo = redisSupport.readInfoSection("memory");
      usedMem = parseLongSafe(memInfo.getProperty("used_memory"), 0L);
      usedMemHuman = memInfo.getProperty("used_memory_human", formatBytes(usedMem));
      long rawMax = parseLongSafe(memInfo.getProperty("maxmemory"), 0L);
      if (rawMax > 0) {
        maxMem = rawMax;
        maxConfigured = true;
      }

      Properties serverInfo = redisSupport.readInfoSection("server");
      long rawUptime = parseLongSafe(serverInfo.getProperty("uptime_in_seconds"), -1L);
      if (rawUptime >= 0) {
        uptime = rawUptime;
      }
    }

    double usagePct = maxMem > 0
      ? Math.min(100.0, Math.round((usedMem * 1000.0) / maxMem) / 10.0)
      : 0.0;

    return new EngineOverview(
      base.mode(),
      base.connected(),
      base.latencyMs(),
      base.redisVersion(),
      uptime,
      usedMem,
      usedMemHuman,
      maxMem,
      formatBytes(maxMem),
      maxConfigured,
      usagePct,
      base.cacheHits(),
      base.cacheMisses(),
      base.hitRate(),
      base.fallbackCount(),
      totalAppKeys,
      base.message()
    );
  }

  private DomainBoards buildDomainBoards(boolean redisConnected, List<String> allAppKeys) {
    int authKeys = 0;
    int activeTokens = 0;
    int onlineUsers = 0;
    int rateLimitKeys = 0;
    int kbKeys = 0;
    int adminKeys = 0;

    Map<String, LockedAccountItem> lockMap = new HashMap<>();
    List<RateLimitUserItem> rateUsers = new ArrayList<>();

    for (String key : allAppKeys) {
      if (key.startsWith("xq:auth:")) {
        authKeys++;
        if (key.startsWith(RedisKeys.AUTH_TOKEN_PREFIX)) {
          activeTokens++;
        } else if (key.startsWith(RedisKeys.AUTH_USER_TOKENS_PREFIX)) {
          onlineUsers++;
        } else if (key.startsWith(RedisKeys.AUTH_LOGIN_FAIL_PREFIX)) {
          String username = key.substring(RedisKeys.AUTH_LOGIN_FAIL_PREFIX.length());
          int failures = parseIntSafe(redisSupport.peekString(key).orElse("0"));
          long ttl = safeTtl(redisSupport.getTtlSeconds(key));
          if (failures > 0) {
            int maxF = loginAttemptGuard.maxFailures();
            lockMap.put(
              username,
              new LockedAccountItem(username, failures, maxF, failures >= maxF, ttl, "REDIS")
            );
          }
        }
      } else if (key.startsWith("xq:ratelimit:")) {
        rateLimitKeys++;
        RateLimitUserItem item = buildRateLimitItem(key);
        if (item != null) {
          rateUsers.add(item);
        }
      } else if (key.startsWith("xq:kb:")) {
        kbKeys++;
      } else if (key.startsWith("xq:admin:")) {
        adminKeys++;
      }
    }

    // 合并本地降级防爆破记录（降级模式下同样可见且支持一键解锁）
    for (LoginAttemptGuard.LocalFailureSnapshot local : loginAttemptGuard.listLocalFailures()) {
      lockMap.putIfAbsent(
        local.username(),
        new LockedAccountItem(
          local.username(),
          local.failures(),
          loginAttemptGuard.maxFailures(),
          local.locked(),
          local.ttlSeconds(),
          "LOCAL"
        )
      );
    }

    // 降级模式下合并本地限流窗口
    if (!redisConnected) {
      for (AiRateLimiter.LocalRateSnapshot local : aiRateLimiter.listLocalBuckets()) {
        rateUsers.add(
          new RateLimitUserItem(
            local.scope(),
            "chat".equals(local.scope()) ? "AI 流式对话" : "心灵洞察胶囊",
            local.userId(),
            local.count(),
            local.limit(),
            local.throttled(),
            local.ttlSeconds(),
            "LOCAL"
          )
        );
      }
    }

    List<LockedAccountItem> lockedAccounts = lockMap
      .values()
      .stream()
      .sorted(
        Comparator.comparing(LockedAccountItem::locked)
          .reversed()
          .thenComparing(Comparator.comparingInt(LockedAccountItem::failures).reversed())
      )
      .toList();

    rateUsers.sort(
      Comparator.comparing(RateLimitUserItem::throttled)
        .reversed()
        .thenComparing(Comparator.comparingInt(RateLimitUserItem::count).reversed())
    );

    return new DomainBoards(
      new AuthDomainBoard(
        authKeys,
        activeTokens,
        onlineUsers,
        loginAttemptGuard.maxFailures(),
        lockedAccounts
      ),
      new RateLimitDomainBoard(
        rateLimitKeys,
        aiRateLimiter.chatPerMinute(),
        aiRateLimiter.insightPerMinute(),
        rateUsers
      ),
      new CacheDomainBoard(
        "kb",
        RedisKeys.KB_PATTERN,
        "知识库缓存",
        "已发布文章列表、文章详情、分类树及 AI 检索语料",
        kbKeys
      ),
      new CacheDomainBoard(
        "admin",
        RedisKeys.ADMIN_PATTERN,
        "管理统计缓存",
        "运营数据概览多维聚合结果与顶栏待处理预警计数",
        adminKeys
      )
    );
  }

  private RateLimitUserItem buildRateLimitItem(String key) {
    String scope;
    String scopeLabel;
    int limit;
    String userId;
    if (key.startsWith(RedisKeys.RATE_LIMIT_CHAT_PREFIX)) {
      scope = "chat";
      scopeLabel = "AI 流式对话";
      limit = aiRateLimiter.chatPerMinute();
      userId = key.substring(RedisKeys.RATE_LIMIT_CHAT_PREFIX.length());
    } else if (key.startsWith(RedisKeys.RATE_LIMIT_INSIGHT_PREFIX)) {
      scope = "insight";
      scopeLabel = "心灵洞察胶囊";
      limit = aiRateLimiter.insightPerMinute();
      userId = key.substring(RedisKeys.RATE_LIMIT_INSIGHT_PREFIX.length());
    } else {
      return null;
    }
    int count = parseIntSafe(redisSupport.peekString(key).orElse("0"));
    long ttl = safeTtl(redisSupport.getTtlSeconds(key));
    return new RateLimitUserItem(
      scope,
      scopeLabel,
      userId,
      count,
      limit,
      count >= limit,
      ttl,
      "REDIS"
    );
  }

  private List<MaskedKeyEntry> inspectKeys(
    List<String> allAppKeys,
    String domainFilter,
    String keyword
  ) {
    String cleanDomain =
      domainFilter == null || domainFilter.isBlank() ? "all" : domainFilter.trim().toLowerCase();
    String cleanKw = keyword == null ? "" : keyword.trim().toLowerCase();

    List<MaskedKeyEntry> entries = new ArrayList<>();
    for (String rawKey : allAppKeys) {
      String domain = classifyDomain(rawKey);
      if (!"all".equals(cleanDomain) && !cleanDomain.equals(domain)) {
        continue;
      }
      String displayKey = maskKey(rawKey);
      if (!cleanKw.isEmpty() && !displayKey.toLowerCase().contains(cleanKw)) {
        continue;
      }

      String type = redisSupport.getKeyType(rawKey);
      long ttl = safeTtl(redisSupport.getTtlSeconds(rawKey));
      PreviewResult preview = buildSafePreview(rawKey, type);

      entries.add(
        new MaskedKeyEntry(
          displayKey,
          domain,
          domainLabel(domain),
          type,
          ttl,
          preview.text(),
          preview.sizeBytes()
        )
      );
      if (entries.size() >= MAX_BROWSE_KEYS) {
        break;
      }
    }
    return entries;
  }

  private PreviewResult buildSafePreview(String rawKey, String type) {
    // 严格脱敏：绝不回显原始令牌指纹
    if (rawKey.startsWith(RedisKeys.AUTH_TOKEN_PREFIX)) {
      String uid = redisSupport.peekString(rawKey).orElse("?");
      return new PreviewResult("userId=" + uid + "（令牌指纹已脱敏）", uid.length());
    }
    if (rawKey.startsWith(RedisKeys.AUTH_USER_TOKENS_PREFIX)) {
      long devices = redisSupport.getSetSize(rawKey);
      return new PreviewResult("在线会话数：" + devices + "（指纹集合已脱敏）", (int) devices * 64);
    }
    if (rawKey.startsWith(RedisKeys.AUTH_LOGIN_FAIL_PREFIX)) {
      String count = redisSupport.peekString(rawKey).orElse("0");
      return new PreviewResult(
        "连续登录失败 " + count + " / " + loginAttemptGuard.maxFailures() + " 次",
        count.length()
      );
    }
    if (rawKey.startsWith(RedisKeys.RATE_LIMIT_CHAT_PREFIX)) {
      String count = redisSupport.peekString(rawKey).orElse("0");
      return new PreviewResult(
        "当前窗口对话 " + count + " / " + aiRateLimiter.chatPerMinute() + " 次",
        count.length()
      );
    }
    if (rawKey.startsWith(RedisKeys.RATE_LIMIT_INSIGHT_PREFIX)) {
      String count = redisSupport.peekString(rawKey).orElse("0");
      return new PreviewResult(
        "当前窗口洞察 " + count + " / " + aiRateLimiter.insightPerMinute() + " 次",
        count.length()
      );
    }
    if ("string".equalsIgnoreCase(type)) {
      Optional<String> raw = redisSupport.peekString(rawKey);
      if (raw.isEmpty()) {
        return new PreviewResult("(空)", 0);
      }
      String val = raw.get();
      int bytes = val.getBytes(StandardCharsets.UTF_8).length;
      String compact = val.replaceAll("\\s+", " ").trim();
      if (compact.length() > PREVIEW_MAX_CHARS) {
        compact = compact.substring(0, PREVIEW_MAX_CHARS) + "…";
      }
      return new PreviewResult(compact, bytes);
    }
    if ("set".equalsIgnoreCase(type)) {
      long count = redisSupport.getSetSize(rawKey);
      return new PreviewResult("Set 成员数：" + count, 0);
    }
    return new PreviewResult("[" + type + "]", 0);
  }

  private List<DependencyHealth> checkDependencies(RedisSupport.RedisStatusSnapshot redis) {
    List<DependencyHealth> list = new ArrayList<>(3);

    // 1. MySQL 实测连通性与延迟
    long dbStart = System.nanoTime();
    try {
      String version = jdbcTemplate.queryForObject("SELECT VERSION()", String.class);
      long dbLatency = Math.max(1L, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - dbStart));
      list.add(
        new DependencyHealth(
          "mysql",
          "MySQL 主库",
          "UP",
          dbLatency,
          version == null ? "MySQL 8" : "MySQL " + version,
          "核心持久化存储在线，连接池健康"
        )
      );
    } catch (Exception ex) {
      list.add(
        new DependencyHealth(
          "mysql",
          "MySQL 主库",
          "DOWN",
          null,
          "MySQL",
          "连接异常：" + ex.getMessage()
        )
      );
    }

    // 2. Redis 缓存引擎
    String redisDepStatus = switch (redis.mode()) {
      case "ONLINE" -> "UP";
      case "DEGRADED" -> "DEGRADED";
      default -> "DISABLED";
    };
    list.add(
      new DependencyHealth(
        "redis",
        "Redis 缓存引擎",
        redisDepStatus,
        redis.latencyMs(),
        redis.connected() ? "Redis " + (redis.redisVersion() == null ? "7.x" : redis.redisVersion()) : redis.mode(),
        redis.connected()
          ? "加速运行中，已接管鉴权、知识库与限流"
          : "已自动优雅降级，不影响核心读写"
      )
    );

    // 3. AI 引擎（DeepSeek）配置就绪度检测（绝不泄露完整 API Key）
    boolean keyConfigured =
      aiApiKey != null && !aiApiKey.isBlank() && !PLACEHOLDER_API_KEY.equals(aiApiKey.trim());
    String host = extractHost(aiBaseUrl);
    list.add(
      new DependencyHealth(
        "ai",
        "AI 对话引擎",
        keyConfigured ? "UP" : "WARN",
        null,
        aiModel == null || aiModel.isBlank() ? "deepseek-chat" : aiModel,
        keyConfigured
          ? "端点 " + host + " · 密钥已加载，流式 SSE 就绪"
          : "端点 " + host + " · 未检测到真实 API Key（请配置 DEEPSEEK_API_KEY）"
      )
    );

    return list;
  }

  /** 对敏感 Key（如 Token 指纹）执行前后保留、中间打码脱敏。 */
  static String maskKey(String rawKey) {
    if (rawKey != null && rawKey.startsWith(RedisKeys.AUTH_TOKEN_PREFIX)) {
      String fp = rawKey.substring(RedisKeys.AUTH_TOKEN_PREFIX.length());
      if (fp.length() > 10) {
        return RedisKeys.AUTH_TOKEN_PREFIX + fp.substring(0, 6) + "••••" + fp.substring(fp.length() - 4);
      }
      return RedisKeys.AUTH_TOKEN_PREFIX + "••••";
    }
    return rawKey;
  }

  private String classifyDomain(String key) {
    if (key.startsWith("xq:auth:")) return "auth";
    if (key.startsWith("xq:ratelimit:")) return "ratelimit";
    if (key.startsWith("xq:kb:")) return "kb";
    if (key.startsWith("xq:admin:")) return "admin";
    return "other";
  }

  private String domainLabel(String domain) {
    return switch (domain) {
      case "auth" -> "认证与防爆破";
      case "ratelimit" -> "AI 对话限流";
      case "kb" -> "知识库缓存";
      case "admin" -> "管理统计缓存";
      default -> "其他";
    };
  }

  private String extractHost(String url) {
    try {
      String host = URI.create(url).getHost();
      return host == null ? url : host;
    } catch (Exception ignored) {
      return url == null ? "unknown" : url;
    }
  }

  private long safeTtl(Long ttl) {
    return ttl == null ? -1L : ttl;
  }

  private int parseIntSafe(String raw) {
    try {
      return Integer.parseInt(raw.trim());
    } catch (Exception ignored) {
      return 0;
    }
  }

  private long parseLongSafe(String raw, long fallback) {
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    try {
      return Long.parseLong(raw.trim());
    } catch (NumberFormatException ignored) {
      return fallback;
    }
  }

  private String formatBytes(long bytes) {
    if (bytes < 1024) return bytes + " B";
    double kb = bytes / 1024.0;
    if (kb < 1024) return String.format("%.1f KB", kb);
    double mb = kb / 1024.0;
    if (mb < 1024) return String.format("%.1f MB", mb);
    return String.format("%.2f GB", mb / 1024.0);
  }

  private record PreviewResult(String text, int sizeBytes) {}
}
