package com.trendizm.backend.lookup.application.dto;

/**
 * 관리자 신고 목록에 붙일 밈 신고 대상 하나(문서·의견·댓글). 숨김·경고·삭제된 대상도 준다.
 * - authorId: 대상 글을 쓴 회원 id (문서는 처음 만든 회원)
 * - text: 문서는 제목, 의견은 뜻과 설명, 댓글은 내용
 * - status: 문서 public/warned/hidden, 의견 public/hidden, 댓글 public/deleted
 * - memeId, word, sourceUrl: 대상이 속한 문서 (의견·댓글이면 그 의견의 문서). 문서를 찾지 못하면 null
 */
public record MemeAccuseTarget(
        Long id,
        Long authorId,
        String text,
        String status,
        Long memeId,
        String word,
        String sourceUrl
) {
}
