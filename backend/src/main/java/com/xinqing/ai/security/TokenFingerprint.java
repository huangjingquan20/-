package com.xinqing.ai.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** 数据库只保存 token 的 SHA-256 指纹（64 位十六进制），不落明文登录凭证。 */
public final class TokenFingerprint {

  private TokenFingerprint() {}

  public static String of(String token) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("当前环境不支持 SHA-256", exception);
    }
  }
}
