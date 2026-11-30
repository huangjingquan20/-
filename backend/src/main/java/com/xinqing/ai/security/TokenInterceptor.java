package com.xinqing.ai.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xinqing.ai.auth.mapper.TokenMapper;
import com.xinqing.ai.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 统一认证与纵深越权拦截器：
 * 1. 校验 JWT 签名与有效期；
 * 2. 校验 Redis 活跃会话（含 userId/role 一致性），降级时回源 MySQL 台账；
 * 3. 采用「规范化 ServletPath 前缀 + @RequiresAdmin 注解」双重校验防止垂直越权。
 */
@Component
public class TokenInterceptor implements HandlerInterceptor {

  private static final String ADMIN_PATH_PREFIX = "/api/admin";
  private static final String ADMIN_ROLE = "ADMIN";

  private final ObjectMapper objectMapper;
  private final String tokenHeader;
  private final JwtTokenProvider jwtTokenProvider;
  private final TokenMapper tokenMapper;
  private final TokenSessionCache tokenSessionCache;

  public TokenInterceptor(
    ObjectMapper objectMapper,
    @Value("${security.token-header:token}") String tokenHeader,
    JwtTokenProvider jwtTokenProvider,
    TokenMapper tokenMapper,
    TokenSessionCache tokenSessionCache
  ) {
    this.objectMapper = objectMapper;
    this.tokenHeader = tokenHeader;
    this.jwtTokenProvider = jwtTokenProvider;
    this.tokenMapper = tokenMapper;
    this.tokenSessionCache = tokenSessionCache;
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
    throws IOException {
    if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
      return true;
    }

    String rawToken = request.getHeader(tokenHeader);
    JwtTokenProvider.TokenPayload payload = jwtTokenProvider.parse(rawToken);
    if (payload == null) {
      writeJson(response, HttpServletResponse.SC_UNAUTHORIZED, 401, "token无效或已过期");
      return false;
    }

    // 优先查 Redis 活跃令牌缓存（零 SQL），未命中或降级时回源校验 MySQL 台账
    String fingerprint = TokenFingerprint.of(rawToken);
    boolean active = tokenSessionCache.isTokenActive(
      fingerprint,
      payload.userId(),
      payload.role(),
      jwtTokenProvider.ttl(),
      () -> tokenMapper.countActive(fingerprint)
    );
    if (!active) {
      writeJson(response, HttpServletResponse.SC_UNAUTHORIZED, 401, "登录状态已失效，请重新登录");
      return false;
    }

    // 纵深防御：URL 路径前缀与 @RequiresAdmin 注解双重校验管理员权限
    if (requiresAdminAccess(request, handler) && !ADMIN_ROLE.equalsIgnoreCase(payload.role())) {
      writeJson(response, HttpServletResponse.SC_FORBIDDEN, 403, "需要管理员权限");
      return false;
    }

    request.setAttribute("userId", payload.userId());
    request.setAttribute("username", payload.username());
    request.setAttribute("role", payload.role());
    request.setAttribute("token", rawToken);
    return true;
  }

  private boolean requiresAdminAccess(HttpServletRequest request, Object handler) {
    if (isAdminPath(request)) {
      return true;
    }
    if (handler instanceof HandlerMethod method) {
      return (
        method.hasMethodAnnotation(RequiresAdmin.class) ||
        method.getBeanType().isAnnotationPresent(RequiresAdmin.class)
      );
    }
    return false;
  }

  private boolean isAdminPath(HttpServletRequest request) {
    String path = request.getServletPath();
    if (path == null || path.isBlank()) {
      path = request.getRequestURI();
    }
    if (path == null) {
      return false;
    }
    // 规范化多重斜杠，防止 //api/admin 类绕过尝试
    String normalized = path.replaceAll("/+", "/");
    return normalized.equals(ADMIN_PATH_PREFIX) || normalized.startsWith(ADMIN_PATH_PREFIX + "/");
  }

  private void writeJson(
    HttpServletResponse response,
    int status,
    int code,
    String message
  ) throws IOException {
    response.setStatus(status);
    response.setContentType("application/json;charset=UTF-8");
    response.getWriter().write(objectMapper.writeValueAsString(ApiResponse.failure(code, message)));
  }
}
