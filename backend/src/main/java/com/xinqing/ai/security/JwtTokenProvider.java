package com.xinqing.ai.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.time.Duration;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JwtTokenProvider {

  /** 已校验的 Token 载荷。 */
  public record TokenPayload(Long userId, String username, String role) {}

  private final SecretKey secretKey;
  private final Duration ttl;

  public JwtTokenProvider(@Value("${security.jwt-secret}") String secret) {
    this.secretKey = Keys.hmacShaKeyFor(secret.getBytes());
    this.ttl = Duration.ofDays(7);
  }

  public String create(Long userId, String username, String role) {
    Date now = new Date();
    return Jwts
      .builder()
      .id(UUID.randomUUID().toString())
      .claim("userId", userId)
      .claim("username", username)
      .claim("role", role)
      .issuedAt(now)
      .expiration(Date.from(now.toInstant().plusSeconds(ttl.toSeconds())))
      .signWith(secretKey)
      .compact();
  }

  /** 令牌有效期，登录时用它写入台账的过期时间。 */
  public Duration ttl() {
    return ttl;
  }

  public TokenPayload parse(String token) {
    if (token == null || token.isBlank()) {
      return null;
    }
    try {
      Claims claims = Jwts
        .parser()
        .verifyWith(secretKey)
        .build()
        .parseSignedClaims(token)
        .getPayload();
      Object rawUserId = claims.get("userId");
      Long userId = rawUserId instanceof Number number ? number.longValue() : null;
      if (userId == null) {
        return null;
      }
      return new TokenPayload(userId, claims.get("username", String.class), claims.get("role", String.class));
    } catch (JwtException | IllegalArgumentException exception) {
      return null;
    }
  }

  public Long validateAndGetUserId(String token) {
    TokenPayload payload = parse(token);
    return payload == null ? null : payload.userId();
  }
}
