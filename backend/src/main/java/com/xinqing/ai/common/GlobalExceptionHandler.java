package com.xinqing.ai.common;

import com.xinqing.ai.security.TooManyAttemptsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(MethodArgumentNotValidException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  public ApiResponse<Void> handleValidation(MethodArgumentNotValidException exception) {
    String message = exception
      .getBindingResult()
      .getFieldErrors()
      .stream()
      .findFirst()
      .map(error -> error.getDefaultMessage())
      .orElse("请求参数不正确");
    return ApiResponse.failure(400, message);
  }

  @ExceptionHandler(IllegalArgumentException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  public ApiResponse<Void> handleBadRequest(IllegalArgumentException exception) {
    return ApiResponse.failure(400, exception.getMessage());
  }

  @ExceptionHandler(TooManyAttemptsException.class)
  @ResponseStatus(HttpStatus.TOO_MANY_REQUESTS)
  public ApiResponse<Void> handleTooManyAttempts(TooManyAttemptsException exception) {
    return ApiResponse.failure(429, exception.getMessage());
  }

  @ExceptionHandler(Exception.class)
  @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
  public ApiResponse<Void> handleException(Exception exception) {
    log.error("未处理的服务器异常", exception);
    return ApiResponse.failure(500, "服务器内部错误");
  }
}
