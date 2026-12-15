package com.trendizm.backend.accuse.application.port.out.external;

/** 대상 하나의 신고 수 (묶음 조회 결과) */
public record TargetAccuseCount(Long targetId, long count) {
}
