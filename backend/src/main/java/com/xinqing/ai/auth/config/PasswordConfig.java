package com.xinqing.ai.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** 使用 BCrypt(cost=12) 故意慢哈希 + 128-bit 随机盐，同时天然兼容旧库 cost=10 哈希。 */
@Configuration
public class PasswordConfig {

  private static final int BCRYPT_STRENGTH = 12;

  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(BCRYPT_STRENGTH);
  }
}
