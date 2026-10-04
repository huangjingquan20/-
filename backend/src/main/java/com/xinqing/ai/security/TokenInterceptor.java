package com.xinqing.ai.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xinqing.ai.auth.mapper.TokenMapper;
import com.xinqing.ai.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class TokenInterceptor implements HandlerInterceptor {

  private static final String ADMIN_PATH_PREFIX = "/api/admin";
  private static final String ADMIN_ROLE = "ADMIN";

  private final ObjectMapper objectMapper;
  private final String tokenHeader;
  private final JwtTokenProvider jwtTokenProvider;
  private final TokenMapper tokenMapper;

  public TokenInterceptor(
    ObjectMapper objectMapper,
    @Value("${security.token-header:token}") String tokenHeader,
    JwtTokenProvider jwtTokenProvider,
    TokenMapper tokenMapper
  ) {
    this.objectMapper = objectMapper;
    this.tokenHeader = tokenHeader;
    this.jwtTokenProvider = jwtTokenProvider;
    this.tokenMapper = tokenMapper;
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
    // 令牌必须还在台账里且未被吊销，退出登录后立即失效
    if (tokenMapper.countActive(TokenFingerprint.of(rawToken)) == 0) {
      writeJson(response, HttpServletResponse.SC_UNAUTHORIZED, 401, "登录状态已失效，请重新登录");
      return false;
    }
    if (isAdminPath(request) && !ADMIN_ROLE.equalsIgnoreCase(payload.role())) {
      writeJson(response, HttpServletResponse.SC_FORBIDDEN, 403, "需要管理员权限");
      return false;
    }

    request.setAttribute("userId", payload.userId());
    request.setAttribute("username", payload.username());
    request.setAttribute("role", payload.role());
    request.setAttribute("token", rawToken);
    return true;
  }

  private boolean isAdminPath(HttpServletRequest request) {
    return request.getRequestURI().startsWith(ADMIN_PATH_PREFIX);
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
