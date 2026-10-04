package com.xinqing.ai.security;

/** 登录失败次数过多，对应 HTTP 429。 */
public class TooManyAttemptsException extends RuntimeException {

  public TooManyAttemptsException(String message) {
    super(message);
  }
}
