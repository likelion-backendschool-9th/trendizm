package com.trendizm.backend.accuse.application.dto;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 관리자 신고 목록(처리 대기)의 대상 하나. 처리 대기 신고만 센다.
 * target은 대상 테이블 이름(예: "memes")이다. 여러 테이블을 한 목록으로 볼 때 어느 대상인지 구분한다.
 * reasonCounts는 사유 slug별 건수(사유 enum 순서, 0건인 사유는 빠진다). 예: { "hate": 2, "etc": 1 }
 * firstAccusedAt, lastAccusedAt은 처리 대기 신고 중 처음과 마지막 신고 시각이다.
 * 대상의 내용(단어·글 등)은 accuse가 모르므로, 부른 쪽이 target·targetId로 찾아 붙인다.
 */
public record AccuseTargetSummaryResponse(
        String target,
        Long targetId,
        long openCount,
        Map<String, Long> reasonCounts,
        LocalDateTime firstAccusedAt,
        LocalDateTime lastAccusedAt
) {
}
