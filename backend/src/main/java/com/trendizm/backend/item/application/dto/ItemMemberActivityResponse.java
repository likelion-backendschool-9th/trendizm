package com.trendizm.backend.item.application.dto;

import java.time.LocalDateTime;

/**
 * 회원이 쓴 질문 글·추천 아이템·아이템 댓글 한 줄. 댓글은 title이 없다.
 * target은 질문 글이다. 질문 글 자체는 target이 그 글이다.
 * openable은 이 글과 질문 글이 모두 사용자 화면에 보일 때 true다
 */
public record ItemMemberActivityResponse(
        long id,
        LocalDateTime createdAt,
        String title,
        String content,
        boolean hidden,
        long targetId,
        String targetName,
        boolean openable
) {
}
