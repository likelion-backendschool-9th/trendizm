package com.trendizm.backend.item.application.dto.command;

/** 내 댓글 수정. content는 앞뒤 공백을 지운 값 */
public record UpdateItemCommentCommand(
        Long commentId,
        Long userId,
        String content
) {
}
