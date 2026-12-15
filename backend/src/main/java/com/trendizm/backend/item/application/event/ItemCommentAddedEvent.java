package com.trendizm.backend.item.application.event;

/**
 * 질문 글에 댓글·답글이 달렸다. 질문 작성자와 (답글이면) 부모 댓글 작성자에게 알림을 보낼 때 쓴다. 커밋된 뒤 받는다.
 * - questionAuthorId: 알림을 받을 질문 작성자. 질문 작성자가 댓글 쓴 회원을 차단했으면 null(알리지 않는다)
 * - parentAuthorId: 답글이면 부모 댓글을 쓴 회원, 댓글이면 null. 부모 댓글 작성자가 답글 쓴 회원을 차단했어도 null
 */
public record ItemCommentAddedEvent(
        Long questionId,
        String questionTitle,
        Long questionAuthorId,
        Long commentId,
        Long commenterId,
        Long parentAuthorId
) {
}
