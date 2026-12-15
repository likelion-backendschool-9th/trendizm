package com.trendizm.backend.lookup.application.dto;

import java.time.LocalDateTime;

/**
 * 회원이 쓴 밈 의견 또는 댓글 한 줄. 댓글은 title이 없다.
 * target은 밈 문서(단어)다. openable은 이 글과 밈 문서가 모두 사용자 화면에 보일 때 true다
 */
public record MemeMemberActivityResponse(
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
