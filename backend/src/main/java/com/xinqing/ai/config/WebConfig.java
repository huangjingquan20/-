package com.xinqing.ai.config;

import com.xinqing.ai.security.TokenInterceptor;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

  private final TokenInterceptor tokenInterceptor;
  private final String[] allowedOrigins;

  public WebConfig(
    TokenInterceptor tokenInterceptor,
    @Value(
      "${security.allowed-origins:http://localhost:5174,http://127.0.0.1:5174}"
    ) String allowedOrigins
  ) {
    this.tokenInterceptor = tokenInterceptor;
    this.allowedOrigins = Arrays
      .stream(allowedOrigins.split(","))
      .map(String::trim)
      .filter(origin -> !origin.isEmpty())
      .toArray(String[]::new);
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry
      .addInterceptor(tokenInterceptor)
      .addPathPatterns("/api/**")
      .excludePathPatterns(
        "/api/user/login",
        "/api/user/register",
        // 知识库是公开只读内容，写操作统一放在 /api/admin/** 下并强制 ADMIN
        "/api/knowledge/**"
      );
  }

  @Override
  public void addCorsMappings(CorsRegistry registry) {
    registry
      .addMapping("/api/**")
      .allowedOriginPatterns(allowedOrigins)
      .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
      .allowedHeaders("Content-Type", "token", "Accept", "Authorization")
      .maxAge(3600);
  }
}
