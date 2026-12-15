package com.trendizm.backend.auth.application.port.out.external;

import java.time.Instant;

/** 저장소에서 꺼낸 재설정 토큰 정보. issuedAt은 링크를 만든 시각(그 뒤에 비밀번호가 바뀌었으면 링크를 거절한다) */
public record PasswordResetEntry(Long memberId, Instant issuedAt) {
}
