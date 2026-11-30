package com.xinqing.ai.cache;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xinqing.ai.knowledge.mapper.ArticleMapper;
import com.xinqing.ai.knowledge.mapper.CategoryMapper;
import com.xinqing.ai.knowledge.model.KnowledgeArticle;
import com.xinqing.ai.knowledge.service.ArticleService;
import com.xinqing.ai.security.LoginAttemptGuard;
import com.xinqing.ai.security.TokenSessionCache;
import com.xinqing.ai.security.TooManyAttemptsException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

class RedisCacheAndRateLimitTest {

  @Test
  void rateLimiterEnforcesLimitInRedisOnlineMode() {
    RedisSupport redis = mock(RedisSupport.class);
    when(redis.executeLuaLong(any(), anyList(), anyString()))
      .thenReturn(20 * 10000L + 42L)
      .thenReturn(21 * 10000L + 39L);

    AiRateLimiter limiter = new AiRateLimiter(redis, 20, 6);
    assertDoesNotThrow(() -> limiter.checkChatLimit(1001L));

    TooManyAttemptsException ex = assertThrows(
      TooManyAttemptsException.class,
      () -> limiter.checkChatLimit(1001L)
    );
    assertTrue(ex.getMessage().contains("20"));
    assertTrue(ex.getMessage().contains("39 秒"));
  }

  @Test
  void rateLimiterFallsBackToLocalMemoryWhenRedisUnavailable() {
    RedisSupport degradedRedis = new RedisSupport(
      (StringRedisTemplate) null,
      new ObjectMapper(),
      false
    );
    AiRateLimiter limiter = new AiRateLimiter(degradedRedis, 2, 1);

    assertDoesNotThrow(() -> limiter.checkChatLimit(2001L));
    assertDoesNotThrow(() -> limiter.checkChatLimit(2001L));
    assertThrows(TooManyAttemptsException.class, () -> limiter.checkChatLimit(2001L));

    assertDoesNotThrow(() -> limiter.checkInsightLimit(2001L));
    assertThrows(TooManyAttemptsException.class, () -> limiter.checkInsightLimit(2001L));
  }

  @Test
  void loginAttemptGuardFallsBackGracefullyWhenRedisDisabled() {
    RedisSupport degradedRedis = new RedisSupport(
      (StringRedisTemplate) null,
      new ObjectMapper(),
      false
    );
    LoginAttemptGuard guard = new LoginAttemptGuard(degradedRedis);

    for (int i = 0; i < 5; i++) {
      guard.recordFailure("Alice");
    }
    assertThrows(TooManyAttemptsException.class, () -> guard.requireAllowed("alice"));

    guard.clear("ALICE");
    assertDoesNotThrow(() -> guard.requireAllowed("alice"));

    RedisSupport.RedisStatusSnapshot status = degradedRedis.probeStatus();
    assertEquals("DISABLED", status.mode());
    assertFalse(status.connected());
  }

  @Test
  void tokenSessionCacheSkipsDbOnHitAndBackfillsOnMiss() {
    RedisSupport redis = mock(RedisSupport.class);
    when(redis.isUsable()).thenReturn(true);
    TokenSessionCache cache = new TokenSessionCache(redis);

    // 1. Redis 命中且身份角色一致：完全不查数据库
    when(redis.getString(RedisKeys.authToken("fp-hit"))).thenReturn(Optional.of("7:USER"));
    AtomicInteger dbCalls = new AtomicInteger(0);
    assertTrue(
      cache.isTokenActive("fp-hit", 7L, "USER", Duration.ofDays(7), () -> {
        dbCalls.incrementAndGet();
        return 1;
      })
    );
    assertEquals(0, dbCalls.get());

    // 1b. 若缓存角色与 Token 声明角色不一致：立即拒绝
    assertFalse(cache.isTokenActive("fp-hit", 7L, "ADMIN", Duration.ofDays(7), () -> 1));

    // 2. Redis 未命中但数据库有效：回源查库并回填 Redis
    when(redis.getString(RedisKeys.authToken("fp-miss"))).thenReturn(Optional.empty());
    assertTrue(cache.isTokenActive("fp-miss", 7L, "USER", Duration.ofDays(7), () -> 1));
    verify(redis).setString(eq(RedisKeys.authToken("fp-miss")), eq("7:USER"), eq(Duration.ofDays(7)));
    verify(redis).addToSet(eq(RedisKeys.authUserTokens(7L)), eq("fp-miss"), eq(Duration.ofDays(7)));

    // 3. 强制下线：批量删除该用户全部指纹键
    when(redis.getSetMembers(RedisKeys.authUserTokens(7L))).thenReturn(Set.of("fp-1", "fp-2"));
    cache.revokeAllUserTokens(7L);
    verify(redis).delete(eq(RedisKeys.authUserTokens(7L)));
  }

  @Test
  void articleServiceServesPublishedFromCacheAndEvictsOnUpdate() {
    ArticleMapper articleMapper = mock(ArticleMapper.class);
    CategoryMapper categoryMapper = mock(CategoryMapper.class);
    RedisSupport redis = mock(RedisSupport.class);

    KnowledgeArticle cachedArticle = new KnowledgeArticle();
    cachedArticle.setId(11L);
    cachedArticle.setTitle("呼吸放松练习");
    when(redis.getJson(eq(RedisKeys.KB_PUBLISHED_ARTICLES), any(com.fasterxml.jackson.core.type.TypeReference.class)))
      .thenReturn(Optional.of(List.of(cachedArticle)));

    ArticleService service = new ArticleService(articleMapper, categoryMapper, redis);
    List<KnowledgeArticle> result = service.findPublished();

    assertEquals(1, result.size());
    assertEquals("呼吸放松练习", result.get(0).getTitle());
    verify(articleMapper, never()).findPublished();

    // 更新文章后触发精准缓存失效
    when(articleMapper.findById(11L)).thenReturn(cachedArticle);
    service.update(11L, cachedArticle);
    verify(redis).delete(
      RedisKeys.KB_PUBLISHED_ARTICLES,
      RedisKeys.kbArticle(11L),
      RedisKeys.ADMIN_OVERVIEW
    );
  }

  @Test
  void monitorMasksTokenKeyAndForbidsFlushingAuthDomain() {
    String rawTokenKey = RedisKeys.authToken("0123456789abcdef0123456789abcdef");
    String masked = SystemMonitorService.maskKey(rawTokenKey);
    assertTrue(masked.startsWith("xq:auth:token:012345"));
    assertTrue(masked.endsWith("cdef"));
    assertTrue(masked.contains("••••"));
    assertEquals(RedisKeys.KB_PUBLISHED_ARTICLES, SystemMonitorService.maskKey(RedisKeys.KB_PUBLISHED_ARTICLES));

    RedisSupport support = new RedisSupport((StringRedisTemplate) null, new ObjectMapper(), false);
    assertThrows(IllegalArgumentException.class, () -> support.flushDomain("auth"));
    assertThrows(IllegalArgumentException.class, () -> support.flushDomain("ratelimit"));
    assertEquals(0L, support.flushDomain("kb"));
    assertEquals(0L, support.flushDomain("admin"));

    // 重置限流窗口后应可重新请求
    AiRateLimiter limiter = new AiRateLimiter(support, 1, 1);
    assertDoesNotThrow(() -> limiter.checkChatLimit(3001L));
    assertThrows(TooManyAttemptsException.class, () -> limiter.checkChatLimit(3001L));
    limiter.resetLimit("chat", 3001L);
    assertDoesNotThrow(() -> limiter.checkChatLimit(3001L));
  }
}
