package com.trendizm.backend.auth.application.port.out.external;

import java.time.Instant;

/**
 * 리프레시 토큰에 저장해 둔 값. rememberMe는 다시 발급할 때도 "로그인 상태 유지"를 이어 가려고 저장한다.
 * loginAt은 이 기기에서 로그인(또는 가입)한 시각이다. 재발급해도 바뀌지 않고 그대로 이어진다.
 * 비밀번호를 바꾼 시각보다 이르면 재발급을 막는다. 이 값을 저장하기 전에 발급된 토큰은 Instant.EPOCH로 본다
 */
public record RefreshTokenEntry(Long memberId, boolean rememberMe, Instant loginAt) {
}
