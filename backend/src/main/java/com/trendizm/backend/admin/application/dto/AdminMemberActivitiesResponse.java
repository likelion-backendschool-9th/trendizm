package com.trendizm.backend.admin.application.dto;

import java.time.LocalDateTime;

/**
 * 회원이 쓴 활동 한 줄. kind는 MemberActivityKind.slug.
 * title은 댓글이면 null이다. targetName은 밈 단어, 질문 제목, 평점 콘텐츠 제목이다.
 * openable은 그 글과 대상이 모두 사용자 화면에 보일 때만 true다.
 * sentiment는 평점 후기만 "like"·"dislike"이고(사용자 화면의 탭), 다른 종류는 null이다
 */
public record AdminMemberActivitiesResponse(
        String kind,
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
