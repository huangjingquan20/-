package com.xinqing.ai.auth.config;

import com.xinqing.ai.auth.mapper.UserMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DemoUserInitializer implements CommandLineRunner {

  private final UserMapper userMapper;
  private final PasswordEncoder passwordEncoder;

  /** 演示账号开关，上线前置为 false，避免默认密码账号被利用。 */
  @Value("${demo.accounts.enabled:true}")
  private boolean enabled;

  public DemoUserInitializer(UserMapper userMapper, PasswordEncoder passwordEncoder) {
    this.userMapper = userMapper;
    this.passwordEncoder = passwordEncoder;
  }

  @Override
  public void run(String... args) {
    if (!enabled) {
      return;
    }
    createIfMissing("user", "123456", "USER", 0, "user@demo.com");
    createIfMissing("admin", "admin123", "ADMIN", 1, "admin@demo.com");
  }

  private void createIfMissing(String username, String password, String role, int userType, String email) {
    if (userMapper.findByUsername(username) != null) {
      return;
    }
    UserMapper.UserRecord user = new UserMapper.UserRecord();
    user.setUsername(username);
    user.setEmail(email);
    user.setPasswordHash(passwordEncoder.encode(password));
    user.setRole(role);
    user.setUserType(userType);
    userMapper.insert(user);
  }
}
