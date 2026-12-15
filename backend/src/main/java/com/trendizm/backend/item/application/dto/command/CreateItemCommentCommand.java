package com.trendizm.backend.item.application.dto.command;

/** 댓글 작성. parentId가 null이면 댓글, 값이 있으면 그 댓글에 다는 대댓글 */
public record CreateItemCommentCommand(Long questionId, Long parentId, Long userId, String content) {
}
