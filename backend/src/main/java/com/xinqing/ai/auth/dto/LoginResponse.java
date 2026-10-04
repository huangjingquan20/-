package com.xinqing.ai.auth.dto;

public record LoginResponse(String token, Long userId, String username, String role) {}
