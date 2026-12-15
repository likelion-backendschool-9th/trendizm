package com.trendizm.backend.auth.application.dto;

/**
 * GET /api/auth/check-nickname 응답. 이메일 확인(GET /api/auth/check-email)과 같은 모양이다.
 * 이메일·닉네임 중복 확인 결과. 예: { "available": true }
 */
public record AuthCheckNicknameResponse(boolean available) {
}
