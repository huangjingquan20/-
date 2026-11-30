package com.xinqing.ai.auth.controller;

import com.xinqing.ai.auth.dto.LoginRequest;
import com.xinqing.ai.auth.dto.LoginResponse;
import com.xinqing.ai.auth.dto.RegisterRequest;
import com.xinqing.ai.auth.service.AuthService;
import com.xinqing.ai.common.ApiResponse;
import com.xinqing.ai.security.DataMasker;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user")
public class AuthController {

  private final AuthService authService;

  public AuthController(AuthService authService) {
    this.authService = authService;
  }

  @PostMapping("/login")
  public ApiResponse<LoginResponse> login(
    @Valid @RequestBody LoginRequest request,
    HttpServletRequest httpRequest
  ) {
    return ApiResponse.success(authService.login(request, DataMasker.extractClientIp(httpRequest)));
  }

  @PostMapping("/register")
  public ApiResponse<Void> register(
    @Valid @RequestBody RegisterRequest request,
    HttpServletRequest httpRequest
  ) {
    authService.register(request, DataMasker.extractClientIp(httpRequest));
    return ApiResponse.success(null);
  }

  /** 退出登录：吊销当前 token，之后再用同一个 token 请求会被 401 拦截。 */
  @PostMapping("/logout")
  public ApiResponse<Void> logout(@RequestAttribute(name = "token", required = false) String token) {
    authService.logout(token);
    return ApiResponse.success(null);
  }
}
