package com.trendizm.backend.accuse.application.port.out;

import java.time.LocalDateTime;

/** 대상별 처리된 신고 수와 마지막 처리 시각 (묶음 조회 결과) */
public record ClosedAccuseCount(String target, Long targetId, long count, LocalDateTime lastClosedAt) {
}
