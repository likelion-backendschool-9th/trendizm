package com.trendizm.backend.auth.application.dto;

/**
 * GET /api/auth/me 응답.
 * 로그인한 회원 정보. role은 "USER" 또는 "ADMIN"
 */
public record AuthMeResponse(Long id, String nickname, String role) {
}
