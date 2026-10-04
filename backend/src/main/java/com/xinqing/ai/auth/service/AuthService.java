package com.xinqing.ai.auth.service;

import com.xinqing.ai.auth.dto.LoginRequest;
import com.xinqing.ai.auth.dto.LoginResponse;
import com.xinqing.ai.auth.dto.RegisterRequest;
import com.xinqing.ai.auth.mapper.TokenMapper;
import com.xinqing.ai.auth.mapper.UserMapper;
import com.xinqing.ai.security.JwtTokenProvider;
import com.xinqing.ai.security.LoginAttemptGuard;
import com.xinqing.ai.security.TokenFingerprint;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

  private static final Logger log = LoggerFactory.getLogger(AuthService.class);

  private final UserMapper userMapper;
  private final TokenMapper tokenMapper;
  private final PasswordEncoder passwordEncoder;
  private final JwtTokenProvider jwtTokenProvider;
  private final LoginAttemptGuard loginAttemptGuard;

  public AuthService(
    UserMapper userMapper,
    TokenMapper tokenMapper,
    PasswordEncoder passwordEncoder,
    JwtTokenProvider jwtTokenProvider,
    LoginAttemptGuard loginAttemptGuard
  ) {
    this.userMapper = userMapper;
    this.tokenMapper = tokenMapper;
    this.passwordEncoder = passwordEncoder;
    this.jwtTokenProvider = jwtTokenProvider;
    this.loginAttemptGuard = loginAttemptGuard;
  }

  public LoginResponse login(LoginRequest request) {
    String username = request.username().trim();
    loginAttemptGuard.requireAllowed(username);

    UserMapper.UserRecord user = userMapper.findByUsername(username);
    if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
      loginAttemptGuard.recordFailure(username);
      throw new IllegalArgumentException("用户名或密码错误");
    }

    loginAttemptGuard.clear(username);
    String token = jwtTokenProvider.create(user.getId(), user.getUsername(), user.getRole());
    tokenMapper.purgeExpired();
    tokenMapper.save(
      user.getId(),
      TokenFingerprint.of(token),
      LocalDateTime.now().plus(jwtTokenProvider.ttl())
    );
    return new LoginResponse(token, user.getId(), user.getUsername(), user.getRole());
  }

  /**
   * 注册一律创建普通用户：管理员只能由运维在数据库或初始化脚本里创建，
   * 不接受请求参数里的角色或用户类型，避免自己给自己发管理员账号。
   */
  public void register(RegisterRequest request) {
    if (!request.password().equals(request.confirmPassword())) {
      throw new IllegalArgumentException("两次输入的密码不一致");
    }
    if (userMapper.findByUsername(request.username().trim()) != null) {
      throw new IllegalArgumentException("用户名已被注册");
    }
    if (userMapper.findByEmail(request.email().trim().toLowerCase()) != null) {
      throw new IllegalArgumentException("邮箱已被注册");
    }

    UserMapper.UserRecord user = new UserMapper.UserRecord();
    user.setUsername(request.username().trim());
    user.setEmail(request.email().trim().toLowerCase());
    user.setNickname(request.nickname());
    user.setPhone(request.phone());
    user.setPasswordHash(passwordEncoder.encode(request.password()));
    user.setUserType(0);
    user.setRole("USER");
    userMapper.insert(user);
  }

  /** 退出登录：把令牌标记为已吊销，之后同一个 token 再发请求会被拦截。 */
  public void logout(String token) {
    if (token == null || token.isBlank()) {
      return;
    }
    tokenMapper.revoke(TokenFingerprint.of(token));
    log.info("已吊销一个登录令牌");
  }
}
