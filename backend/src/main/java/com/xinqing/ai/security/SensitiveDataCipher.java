package com.xinqing.ai.security;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 数据库敏感隐私字段透明加解密组件（AES-256-GCM 认证加密）：
 * - 每次加密自动生成随机 12 字节 IV + 128-bit 认证标签（相同明文每次密文不同，防篡改与模式分析）；
 * - 密文统一带版本前缀 "ENC:v1:"，便于未来密钥轮换；
 * - 读取时若不含前缀则按历史明文原样返回，实现零停机、无破坏平滑兼容。
 */
@Component
public class SensitiveDataCipher {

  private static final Logger log = LoggerFactory.getLogger(SensitiveDataCipher.class);
  public static final String PREFIX_V1 = "ENC:v1:";
  private static final String DEFAULT_DEV_KEY =
    "dev-only-xinqing-aes256-key-please-override-in-prod";
  private static final String TRANSFORMATION = "AES/GCM/NoPadding";
  private static final int IV_LENGTH_BYTES = 12;
  private static final int TAG_LENGTH_BITS = 128;

  private final SecretKey secretKey;
  private final SecureRandom secureRandom = new SecureRandom();

  @Autowired
  public SensitiveDataCipher(
    @Value("${security.data-encryption-key:" + DEFAULT_DEV_KEY + "}") String rawKey
  ) {
    if (rawKey == null || rawKey.isBlank() || DEFAULT_DEV_KEY.equals(rawKey.trim())) {
      log.warn("当前使用开发默认数据加密密钥，生产部署请务必通过环境变量 DATA_ENCRYPTION_KEY 覆盖");
    }
    String material = (rawKey == null || rawKey.isBlank()) ? DEFAULT_DEV_KEY : rawKey.trim();
    this.secretKey = deriveAes256Key(material);
  }

  public boolean isEncrypted(String value) {
    return value != null && value.startsWith(PREFIX_V1);
  }

  public String encrypt(String plaintext) {
    if (plaintext == null || plaintext.isEmpty()) {
      return plaintext;
    }
    if (isEncrypted(plaintext)) {
      return plaintext;
    }
    try {
      byte[] iv = new byte[IV_LENGTH_BYTES];
      secureRandom.nextBytes(iv);

      Cipher cipher = Cipher.getInstance(TRANSFORMATION);
      cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
      byte[] cipherBytes = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

      ByteBuffer buffer = ByteBuffer.allocate(iv.length + cipherBytes.length);
      buffer.put(iv);
      buffer.put(cipherBytes);
      return PREFIX_V1 + Base64.getEncoder().encodeToString(buffer.array());
    } catch (GeneralSecurityException ex) {
      throw new IllegalStateException("敏感数据加密失败", ex);
    }
  }

  public String decrypt(String stored) {
    if (stored == null || stored.isEmpty()) {
      return stored;
    }
    // 平滑兼容历史存量明文记录
    if (!isEncrypted(stored)) {
      return stored;
    }
    try {
      byte[] payload = Base64.getDecoder().decode(stored.substring(PREFIX_V1.length()));
      if (payload.length <= IV_LENGTH_BYTES) {
        throw new IllegalStateException("密文格式损坏");
      }
      byte[] iv = new byte[IV_LENGTH_BYTES];
      byte[] cipherBytes = new byte[payload.length - IV_LENGTH_BYTES];
      System.arraycopy(payload, 0, iv, 0, IV_LENGTH_BYTES);
      System.arraycopy(payload, IV_LENGTH_BYTES, cipherBytes, 0, cipherBytes.length);

      Cipher cipher = Cipher.getInstance(TRANSFORMATION);
      cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
      byte[] plainBytes = cipher.doFinal(cipherBytes);
      return new String(plainBytes, StandardCharsets.UTF_8);
    } catch (GeneralSecurityException | IllegalArgumentException ex) {
      throw new IllegalStateException("敏感数据解密或完整性校验失败", ex);
    }
  }

  private static SecretKey deriveAes256Key(String secret) {
    try {
      MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
      byte[] keyBytes = sha256.digest(secret.getBytes(StandardCharsets.UTF_8));
      return new SecretKeySpec(keyBytes, "AES");
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("JVM 缺少 SHA-256 算法支持", ex);
    }
  }
}
