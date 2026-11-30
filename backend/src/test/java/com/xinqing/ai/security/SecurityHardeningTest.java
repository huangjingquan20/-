package com.xinqing.ai.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xinqing.ai.auth.config.PasswordConfig;
import com.xinqing.ai.auth.mapper.TokenMapper;
import com.xinqing.ai.knowledge.controller.AdminArticleController;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.method.HandlerMethod;

class SecurityHardeningTest {

  @Test
  void aes256GcmEncryptsWithRandomIvAndDetectsTampering() {
    SensitiveDataCipher cipher = new SensitiveDataCipher("unit-test-strong-secret-key-2026");
    String plain = "最近压力非常大，夜里经常失眠睡不着，手机号 13812348888";

    String enc1 = cipher.encrypt(plain);
    String enc2 = cipher.encrypt(plain);

    assertTrue(cipher.isEncrypted(enc1));
    assertTrue(cipher.isEncrypted(enc2));
    // 同一明文因随机 IV 每次加密结果不同，防模式分析
    assertNotEquals(enc1, enc2);
    assertEquals(plain, cipher.decrypt(enc1));
    assertEquals(plain, cipher.decrypt(enc2));

    // 幂等性：已加密文本不再重复加密
    assertEquals(enc1, cipher.encrypt(enc1));

    // 平滑兼容历史存量明文
    assertEquals("历史明文内容", cipher.decrypt("历史明文内容"));

    // 篡改密文末尾字符应触发 GCM 完整性校验失败
    char last = enc1.charAt(enc1.length() - 1);
    String tampered = enc1.substring(0, enc1.length() - 1) + (last == 'A' ? 'B' : 'A');
    assertThrows(IllegalStateException.class, () -> cipher.decrypt(tampered));
  }

  @Test
  void sqlLikeEscapeNeutralizesWildcardsAndCapsLength() {
    assertNull(SqlLikeEscape.escape("   "));
    assertEquals("\\%admin\\_test\\\\x", SqlLikeEscape.escape(" %admin_test\\x "));
    String overlong = "a".repeat(120);
    assertEquals(80, SqlLikeEscape.escape(overlong).length());
  }

  @Test
  void zeroMyBatisDollarSubstitutionAcrossAllMappers() throws Exception {
    Path srcRoot = Path.of("src", "main", "java", "com", "xinqing", "ai");
    assertTrue(Files.isDirectory(srcRoot), "应在 backend 目录下运行测试");
    try (Stream<Path> walk = Files.walk(srcRoot)) {
      List<Path> mappers = walk
        .filter(p -> p.getFileName().toString().endsWith("Mapper.java"))
        .toList();
      assertFalse(mappers.isEmpty(), "应至少扫描到一个 MyBatis Mapper");
      for (Path mapper : mappers) {
        String content = Files.readString(mapper);
        assertFalse(
          content.contains("${"),
          "检测到危险的 MyBatis ${} 字符串拼接，请改为 #{} 参数化：" + mapper
        );
      }
    }
  }

  @Test
  void bcrypt12HashesWithRandomSaltAndSupportsLegacyCost10() {
    PasswordEncoder upgraded = new PasswordConfig().passwordEncoder();
    String h1 = upgraded.encode("XinQing2026!");
    String h2 = upgraded.encode("XinQing2026!");

    assertTrue(h1.startsWith("$2a$12$") || h1.startsWith("$2b$12$"));
    assertNotEquals(h1, h2);
    assertTrue(upgraded.matches("XinQing2026!", h1));

    // 向后兼容历史 cost=10 演示账号哈希
    String legacyCost10 = new BCryptPasswordEncoder(10).encode("123456");
    assertTrue(upgraded.matches("123456", legacyCost10));
  }

  @Test
  void dataMaskerProtectsPhoneAndEmail() {
    assertEquals("138****8888", DataMasker.maskPhone("13812348888"));
    assertEquals("al***@xinqing.ai", DataMasker.maskEmail("alice@xinqing.ai"));
    assertEquals("a***@xinqing.ai", DataMasker.maskEmail("a@xinqing.ai"));
  }

  @Test
  void tokenInterceptorEnforcesRequiresAdminAndNormalizedAdminPath() throws Exception {
    JwtTokenProvider jwt = new JwtTokenProvider(
      "test-secret-key-at-least-32-bytes-long-for-hmac-sha256"
    );
    TokenMapper tokenMapper = mock(TokenMapper.class);
    TokenSessionCache sessionCache = mock(TokenSessionCache.class);
    when(sessionCache.isTokenActive(anyString(), anyLong(), anyString(), any(), any()))
      .thenReturn(true);

    TokenInterceptor interceptor = new TokenInterceptor(
      new ObjectMapper(),
      "token",
      jwt,
      tokenMapper,
      sessionCache
    );
    String userToken = jwt.create(10L, "normalUser", "USER");
    String adminToken = jwt.create(1L, "rootAdmin", "ADMIN");

    // 1. 即使挂在非 /api/admin 路径，标注了 @RequiresAdmin 仍必须拦截普通用户（403）
    HandlerMethod adminAnnotatedHandler = new HandlerMethod(
      new DummyAdminEndpoint(),
      DummyAdminEndpoint.class.getMethod("secretOp")
    );
    MockHttpServletRequest req1 = new MockHttpServletRequest("GET", "/api/internal/secret");
    req1.setServletPath("/api/internal/secret");
    req1.addHeader("token", userToken);
    MockHttpServletResponse res1 = new MockHttpServletResponse();
    assertFalse(interceptor.preHandle(req1, res1, adminAnnotatedHandler));
    assertEquals(403, res1.getStatus());

    // 2. 双斜杠路径 //api/admin/users 同样拦截普通用户（403）
    MockHttpServletRequest req2 = new MockHttpServletRequest("GET", "//api/admin/users");
    req2.setServletPath("//api/admin/users");
    req2.addHeader("token", userToken);
    MockHttpServletResponse res2 = new MockHttpServletResponse();
    assertFalse(interceptor.preHandle(req2, res2, new Object()));
    assertEquals(403, res2.getStatus());

    // 3. 管理员访问 @RequiresAdmin 接口放行
    MockHttpServletRequest req3 = new MockHttpServletRequest("GET", "/api/internal/secret");
    req3.setServletPath("/api/internal/secret");
    req3.addHeader("token", adminToken);
    MockHttpServletResponse res3 = new MockHttpServletResponse();
    assertTrue(interceptor.preHandle(req3, res3, adminAnnotatedHandler));
  }

  @Test
  void articleDtoBlocksJavascriptCoverUrl() {
    Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
    AdminArticleController.ArticleCreateRequest badCover =
      new AdminArticleController.ArticleCreateRequest(
        "正念呼吸指南",
        "情绪管理",
        "摘要",
        "正文内容",
        "管理员",
        "已发布",
        "javascript:alert(1)",
        "呼吸"
      );
    var violations = validator.validate(badCover);
    assertFalse(violations.isEmpty(), "应拦截 javascript: 伪协议封面 URL");
  }

  @RequiresAdmin
  static class DummyAdminEndpoint {
    public void secretOp() {}
  }
}
