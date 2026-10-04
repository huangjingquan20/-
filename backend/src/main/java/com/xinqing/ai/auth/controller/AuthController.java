package com.xinqing.ai.auth.controller;

import com.xinqing.ai.auth.dto.LoginRequest;
import com.xinqing.ai.auth.dto.LoginResponse;
import com.xinqing.ai.auth.dto.RegisterRequest;
import com.xinqing.ai.auth.service.AuthService;
import com.xinqing.ai.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.PostMapping;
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
  public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
    return ApiResponse.success(authService.login(request));
  }

  @PostMapping("/register")
  public ApiResponse<Void> register(@Valid @RequestBody RegisterRequest request) {
    authService.register(request);
    return ApiResponse.success(null);
  }

  /** 退出登录：吊销当前 token，之后再用同一个 token 请求会被 401 拦截。 */
  @PostMapping("/logout")
  public ApiResponse<Void> logout(@RequestAttribute(name = "token", required = false) String token) {
    authService.logout(token);
    return ApiResponse.success(null);
  }
}
