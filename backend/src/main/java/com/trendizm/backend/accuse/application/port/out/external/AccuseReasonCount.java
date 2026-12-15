package com.trendizm.backend.accuse.application.port.out.external;

import com.trendizm.backend.accuse.domain.enums.AccuseReason;

/** 대상·사유별 신고 수 (묶음 조회 결과). 처리 대기·처리됨 조회가 같이 쓴다 */
public record AccuseReasonCount(String target, Long targetId, AccuseReason reason, long count) {
}
