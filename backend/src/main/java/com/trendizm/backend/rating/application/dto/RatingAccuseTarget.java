package com.trendizm.backend.rating.application.dto;

import java.time.LocalDateTime;

/**
 * 관리자 신고 목록에 붙일 평점 후기 하나.
 * - authorId: 후기 작성자 id
 * - title, text: 후기 한줄 제목과 본문
 * - status: 후기에는 아직 숨김 상태가 없어 public. 속한 콘텐츠가 숨김이면 content_hidden
 * - contentId, contentTitle: 후기가 속한 콘텐츠. 찾지 못하면 contentTitle이 null
 * - sentiment: like, dislike
 * - updatedAt: 후기를 마지막으로 고친 시각. 같은 회원이 다시 저장하면 같은 행을 고치므로, 신고보다 늦으면 신고 뒤에 내용이 바뀐 것이다
 */
public record RatingAccuseTarget(
        Long id,
        Long authorId,
        String title,
        String text,
        String status,
        Long contentId,
        String contentTitle,
        String sentiment,
        LocalDateTime updatedAt
) {
}
