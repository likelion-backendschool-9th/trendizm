package com.trendizm.backend.accuse.application.port.out;

import com.trendizm.backend.accuse.domain.enums.AccuseReason;

/** 대상·사유별 처리 대기 신고 수 (묶음 조회 결과) */
public record OpenReasonCount(String target, Long targetId, AccuseReason reason, long count) {
}
