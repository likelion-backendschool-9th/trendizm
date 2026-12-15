package com.trendizm.backend.accuse.application.port.out.external;

import java.time.LocalDateTime;

/** 대상별 처리 대기 신고 수와 첫 신고·마지막 신고 시각 (묶음 조회 결과) */
public record OpenAccuseCount(String target, Long targetId, long count, LocalDateTime firstAccusedAt,
                              LocalDateTime lastAccusedAt) {
}
