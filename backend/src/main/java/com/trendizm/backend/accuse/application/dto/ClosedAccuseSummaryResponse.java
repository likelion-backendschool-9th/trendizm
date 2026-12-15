package com.trendizm.backend.accuse.application.dto;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 관리자 신고 목록(처리됨)의 대상 하나. 처리된 신고만 센다(여러 번 처리됐으면 기간과 상관없이 모두 합친다).
 * closeAction은 마지막 처리의 slug(예: "hidden", "dismissed")다. 처리 결과를 남기기 전에 닫힌 신고면 null.
 * reasonCounts는 AccuseTargetSummaryResponse와 같은 모양이다.
 */
public record ClosedAccuseSummaryResponse(
        String target,
        Long targetId,
        long closedCount,
        Map<String, Long> reasonCounts,
        String closeAction,
        LocalDateTime lastClosedAt
) {
}
