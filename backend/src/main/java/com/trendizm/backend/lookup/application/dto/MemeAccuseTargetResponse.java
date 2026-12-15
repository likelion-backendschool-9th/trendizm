package com.trendizm.backend.lookup.application.dto;

import java.time.LocalDateTime;

/**
 * 관리자 신고 목록에 붙일 밈 신고 대상 하나(문서·의견·댓글). 숨김·경고·삭제된 대상도 준다.
 * - authorId: 대상 글을 쓴 회원 id (문서는 처음 만든 회원)
 * - text: 문서는 제목, 의견은 뜻과 설명, 댓글은 내용
 * - status: 문서 public/warned/hidden, 의견 public/hidden, 댓글 public/deleted
 * - memeId, word, sourceUrl: 대상이 속한 문서 (의견·댓글이면 그 의견의 문서). 문서를 찾지 못하면 null
 * - updatedAt: 의견·댓글을 마지막으로 고친 시각. 신고보다 늦으면 신고 뒤에 내용이 바뀐 것이다. 삭제된 글과 작성자가 고칠 수 없는 문서는 null
 */
public record MemeAccuseTargetResponse(
        Long id,
        Long authorId,
        String text,
        String status,
        Long memeId,
        String word,
        String sourceUrl,
        LocalDateTime updatedAt
) {
}
