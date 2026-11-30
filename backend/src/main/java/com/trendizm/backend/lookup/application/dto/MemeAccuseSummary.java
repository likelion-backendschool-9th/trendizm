package com.trendizm.backend.lookup.application.dto;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 관리자 신고 목록의 대상 하나. 신고 집계(accuse)에 대상의 밈 정보를 붙인다.
 * - type: memes, interpretations, comments
 * - reasonCounts: 사유 slug별 처리 대기 신고 수. 예: { "hate": 2, "etc": 1 }
 * - authorId: 대상 글을 쓴 회원 id (문서는 처음 만든 회원)
 * - memeId, word, sourceUrl: 대상이 속한 문서 (의견·댓글이면 그 의견의 문서)
 * - text: 문서는 제목, 의견은 뜻과 설명, 댓글은 내용
 * - status: 문서 public/warned/hidden, 의견 public/hidden, 댓글 public/deleted
 * 대상을 찾을 수 없으면(지워진 행 등) 신고 정보만 채우고 나머지는 null이다.
 */
public record MemeAccuseSummary(
        String type,
        Long targetId,
        long openCount,
        Map<String, Long> reasonCounts,
        LocalDateTime lastAccusedAt,
        Long authorId,
        Long memeId,
        String word,
        String sourceUrl,
        String text,
        String status
) {
}
