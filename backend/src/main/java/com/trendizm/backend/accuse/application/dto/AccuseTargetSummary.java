package com.trendizm.backend.accuse.application.dto;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 관리자 신고 목록의 대상 하나. 처리 대기 신고만 센다.
 * reasonCounts는 사유 slug별 건수(사유 enum 순서, 0건인 사유는 빠진다). 예: { "hate": 2, "etc": 1 }
 * 대상의 내용(단어·글 등)은 accuse가 모르므로, 신고를 받은 도메인이 targetId로 찾아 붙인다.
 */
public record AccuseTargetSummary(
        Long targetId,
        long openCount,
        Map<String, Long> reasonCounts,
        LocalDateTime lastAccusedAt
) {
}
