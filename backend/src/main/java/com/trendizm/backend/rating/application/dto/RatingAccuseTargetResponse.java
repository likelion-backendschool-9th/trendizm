package com.trendizm.backend.rating.application.dto;

import java.time.LocalDateTime;

/**
 * 관리자 신고 목록에 붙일 평점 후기 하나.
 * - authorId: 후기 작성자 id
 * - title, text: 후기 한줄 제목과 본문
 * - warning: 작성자가 본문을 가릴 때 쓴 경고문. 가리지 않은 후기면 null
 * - status: public, 관리자가 숨긴 후기면 hidden. 후기는 공개인데 속한 콘텐츠가 숨김이면 content_hidden
 * - contentId, contentTitle: 후기가 속한 콘텐츠. 찾지 못하면 contentTitle이 null
 * - sentiment: like, dislike
 * - updatedAt: 후기를 마지막으로 고친 시각. 같은 회원이 다시 저장하면 같은 행을 고치므로, 신고보다 늦으면 신고 뒤에 내용이 바뀐 것이다
 */
public record RatingAccuseTargetResponse(
        Long id,
        Long authorId,
        String title,
        String text,
        String warning,
        String status,
        Long contentId,
        String contentTitle,
        String sentiment,
        LocalDateTime updatedAt
) {
}
