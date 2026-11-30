package com.xinqing.ai.auth.service;

import com.xinqing.ai.auth.dto.LoginRequest;
import com.xinqing.ai.auth.dto.LoginResponse;
import com.xinqing.ai.auth.dto.RegisterRequest;
import com.xinqing.ai.auth.mapper.TokenMapper;
import com.xinqing.ai.auth.mapper.UserMapper;
import com.xinqing.ai.cache.AiRateLimiter;
import com.xinqing.ai.security.JwtTokenProvider;
import com.xinqing.ai.security.LoginAttemptGuard;
import com.xinqing.ai.security.SecurityAuditService;
import com.xinqing.ai.security.SensitiveDataCipher;
import com.xinqing.ai.security.TokenFingerprint;
import com.xinqing.ai.security.TokenSessionCache;
import com.xinqing.ai.security.TooManyAttemptsException;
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
  private final TokenSessionCache tokenSessionCache;
  private final SensitiveDataCipher sensitiveDataCipher;
  private final AiRateLimiter aiRateLimiter;
  private final SecurityAuditService auditService;
  /** 预计算的哑 BCrypt 哈希，用于在用户不存在时仍执行一次等耗时哈希比对，防止计时侧信道枚举用户名。 */
  private final String dummyPasswordHash;

  public AuthService(
    UserMapper userMapper,
    TokenMapper tokenMapper,
    PasswordEncoder passwordEncoder,
    JwtTokenProvider jwtTokenProvider,
    LoginAttemptGuard loginAttemptGuard,
    TokenSessionCache tokenSessionCache,
    SensitiveDataCipher sensitiveDataCipher,
    AiRateLimiter aiRateLimiter,
    SecurityAuditService auditService
  ) {
    this.userMapper = userMapper;
    this.tokenMapper = tokenMapper;
    this.passwordEncoder = passwordEncoder;
    this.jwtTokenProvider = jwtTokenProvider;
    this.loginAttemptGuard = loginAttemptGuard;
    this.tokenSessionCache = tokenSessionCache;
    this.sensitiveDataCipher = sensitiveDataCipher;
    this.aiRateLimiter = aiRateLimiter;
    this.auditService = auditService;
    this.dummyPasswordHash = passwordEncoder.encode("xinqing-constant-time-dummy-shield");
  }

  public LoginResponse login(LoginRequest request, String clientIp) {
    String username = request.username().trim();
    try {
      loginAttemptGuard.requireAllowed(username);
    } catch (TooManyAttemptsException ex) {
      auditService.record("LOGIN_LOCKED", username, username, clientIp, ex.getMessage());
      throw ex;
    }

    UserMapper.UserRecord user = userMapper.findByUsername(username);
    String storedHash = user == null ? dummyPasswordHash : user.getPasswordHash();
    boolean passwordMatched = passwordEncoder.matches(request.password(), storedHash);
    if (user == null || !passwordMatched) {
      loginAttemptGuard.recordFailure(username);
      throw new IllegalArgumentException("用户名或密码错误");
    }

    loginAttemptGuard.clear(username);
    String token = jwtTokenProvider.create(user.getId(), user.getUsername(), user.getRole());
    String fingerprint = TokenFingerprint.of(token);
    tokenMapper.purgeExpired();
    tokenMapper.save(
      user.getId(),
      fingerprint,
      LocalDateTime.now().plus(jwtTokenProvider.ttl())
    );
    tokenSessionCache.cacheActiveToken(user.getId(), user.getRole(), fingerprint, jwtTokenProvider.ttl());
    auditService.record(
      "LOGIN_SUCCESS",
      user.getUsername(),
      "user#" + user.getId(),
      clientIp,
      "角色=" + user.getRole()
    );
    return new LoginResponse(token, user.getId(), user.getUsername(), user.getRole());
  }

  /**
   * 注册一律创建普通用户：管理员只能由运维在数据库或初始化脚本里创建，
   * 不接受请求参数里的角色或用户类型，避免垂直越权自提管理员。
   */
  public void register(RegisterRequest request, String clientIp) {
    aiRateLimiter.checkRegisterLimit(clientIp);
    if (!request.password().equals(request.confirmPassword())) {
      throw new IllegalArgumentException("两次输入的密码不一致");
    }
    String cleanUsername = request.username().trim();
    String cleanEmail = request.email().trim().toLowerCase();
    if (userMapper.findByUsername(cleanUsername) != null) {
      throw new IllegalArgumentException("用户名已被注册");
    }
    if (userMapper.findByEmail(cleanEmail) != null) {
      throw new IllegalArgumentException("邮箱已被注册");
    }

    String cleanPhone = request.phone() == null ? "" : request.phone().trim();
    UserMapper.UserRecord user = new UserMapper.UserRecord();
    user.setUsername(cleanUsername);
    user.setEmail(cleanEmail);
    user.setNickname(request.nickname() == null ? "" : request.nickname().trim());
    // 手机号使用 AES-256-GCM 加密后落库
    user.setPhone(cleanPhone.isEmpty() ? "" : sensitiveDataCipher.encrypt(cleanPhone));
    user.setPasswordHash(passwordEncoder.encode(request.password()));
    user.setUserType(0);
    user.setRole("USER");
    userMapper.insert(user);
    auditService.record(
      "REGISTER",
      cleanUsername,
      "user#" + user.getId(),
      clientIp,
      "新用户注册成功（手机号已加密存储）"
    );
  }

  /** 退出登录：同步在 MySQL 台账与 Redis 会话缓存中吊销令牌，立即失效。 */
  public void logout(String token) {
    if (token == null || token.isBlank()) {
      return;
    }
    String fingerprint = TokenFingerprint.of(token);
    tokenMapper.revoke(fingerprint);
    JwtTokenProvider.TokenPayload payload = jwtTokenProvider.parse(token);
    tokenSessionCache.revokeToken(fingerprint, payload == null ? null : payload.userId());
    log.info("已吊销一个登录令牌");
  }
}
