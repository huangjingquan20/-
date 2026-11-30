package com.xinqing.ai.security;

import com.xinqing.ai.cache.RedisKeys;
import com.xinqing.ai.cache.RedisSupport;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntSupplier;
import org.springframework.stereotype.Component;

/**
 * 基于 Redis 的登录 Token 活跃态缓存（MySQL user_token 兜底审计）：
 * - 正常鉴权直接走 Redis（零 SQL），并同时校验缓存中的 userId 与 role 一致性；
 * - 退出登录、强制下线、修改角色时双端同步吊销，秒级生效；
 * - Redis 不可用或刚重启时自动回退查询 MySQL，并在命中后自动回填 Redis。
 */
@Component
public class TokenSessionCache {

  private final RedisSupport redisSupport;

  public TokenSessionCache(RedisSupport redisSupport) {
    this.redisSupport = redisSupport;
  }

  public void cacheActiveToken(Long userId, String fingerprint, Duration ttl) {
    cacheActiveToken(userId, null, fingerprint, ttl);
  }

  public void cacheActiveToken(Long userId, String role, String fingerprint, Duration ttl) {
    if (userId == null || fingerprint == null || fingerprint.isBlank()) {
      return;
    }
    String value = (role == null || role.isBlank()) ? String.valueOf(userId) : userId + ":" + role.toUpperCase();
    redisSupport.setString(RedisKeys.authToken(fingerprint), value, ttl);
    redisSupport.addToSet(RedisKeys.authUserTokens(userId), fingerprint, ttl);
  }

  public boolean isTokenActive(
    String fingerprint,
    Long userId,
    Duration backfillTtl,
    IntSupplier dbActiveCountSupplier
  ) {
    return isTokenActive(fingerprint, userId, null, backfillTtl, dbActiveCountSupplier);
  }

  public boolean isTokenActive(
    String fingerprint,
    Long userId,
    String expectedRole,
    Duration backfillTtl,
    IntSupplier dbActiveCountSupplier
  ) {
    if (redisSupport.isUsable()) {
      Optional<String> cachedVal = redisSupport.getString(RedisKeys.authToken(fingerprint));
      if (cachedVal.isPresent()) {
        return matchesCachedIdentity(cachedVal.get(), userId, expectedRole);
      }
      // Redis 在线但未命中：回源校验 MySQL 台账，若仍有效则自动回填
      if (redisSupport.isUsable()) {
        boolean activeInDb = dbActiveCountSupplier.getAsInt() > 0;
        if (activeInDb) {
          cacheActiveToken(userId, expectedRole, fingerprint, backfillTtl);
        }
        return activeInDb;
      }
    }
    // Redis 降级期：直接回源校验 MySQL 活跃台账
    return dbActiveCountSupplier.getAsInt() > 0;
  }

  public void revokeToken(String fingerprint, Long userId) {
    if (fingerprint == null || fingerprint.isBlank()) {
      return;
    }
    redisSupport.delete(RedisKeys.authToken(fingerprint));
    if (userId != null) {
      redisSupport.removeFromSet(RedisKeys.authUserTokens(userId), fingerprint);
    }
  }

  public void revokeAllUserTokens(Long userId) {
    if (userId == null) {
      return;
    }
    String userSetKey = RedisKeys.authUserTokens(userId);
    Set<String> fingerprints = redisSupport.getSetMembers(userSetKey);
    if (!fingerprints.isEmpty()) {
      String[] tokenKeys = fingerprints
        .stream()
        .map(RedisKeys::authToken)
        .toArray(String[]::new);
      redisSupport.delete(tokenKeys);
    }
    redisSupport.delete(userSetKey);
  }

  private boolean matchesCachedIdentity(String cached, Long userId, String expectedRole) {
    if (cached == null || cached.isBlank() || userId == null) {
      return false;
    }
    String[] parts = cached.split(":", 2);
    if (!String.valueOf(userId).equals(parts[0])) {
      return false;
    }
    if (parts.length == 2 && expectedRole != null && !expectedRole.isBlank()) {
      return parts[1].equalsIgnoreCase(expectedRole.trim());
    }
    return true;
  }
}
