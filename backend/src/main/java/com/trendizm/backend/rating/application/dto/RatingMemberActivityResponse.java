package com.trendizm.backend.rating.application.dto;

import java.time.LocalDateTime;

/**
 * 회원이 쓴 평점 후기 한 줄. target은 평점 콘텐츠다.
 * openable은 후기와 콘텐츠가 모두 사용자 화면에 보일 때 true다.
 * sentiment는 좋아요 후기면 "like", 싫어요 후기면 "dislike"다. 사용자 화면은 탭(/rating/{id}/like·dislike)이 나뉜다
 */
public record RatingMemberActivityResponse(
        long id,
        LocalDateTime createdAt,
        String title,
        String content,
        boolean hidden,
        long targetId,
        String targetName,
        boolean openable,
        String sentiment
) {
}
