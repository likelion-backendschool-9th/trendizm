package com.trendizm.backend.item.application.dto.command;

/**
 * 댓글 작성. parentId가 null이면 댓글, 값이 있으면 그 댓글에 다는 대댓글.
 * itemId가 있으면 그 추천 아이템 댓글이다. 대댓글은 이 값을 쓰지 않고 부모 댓글의 아이템을 따른다.
 */
public record CreateItemCommentCommand(Long questionId, Long parentId, Long userId, String content, Long itemId) {

    /** 질문 글 댓글. itemId가 없는 기존 호출 */
    public CreateItemCommentCommand(Long questionId, Long parentId, Long userId, String content) {
        this(questionId, parentId, userId, content, null);
    }
}
