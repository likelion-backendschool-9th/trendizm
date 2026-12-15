package com.trendizm.backend.accuse.application.port.out.external;

import java.time.LocalDateTime;

/** 처리된 신고가 있는 대상과 마지막 처리 시각 (묶음 조회 결과) */
public record ClosedAccuseTarget(String target, Long targetId, LocalDateTime lastClosedAt) {
}
