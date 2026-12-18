package com.trendizm.backend.item.application.event;

/**
 * 질문 글에 댓글·답글이 달렸다. 질문 작성자와 (답글이면) 부모 댓글 작성자에게 알림을 보낼 때 쓴다. 커밋된 뒤 받는다.
 * 추천 아이템 댓글(답글 아님)이면 그 아이템 등록자에게도 이 이벤트를 한 번 더 보낸다(questionAuthorId 자리에 등록자).
 * - questionAuthorId: 새 댓글 알림(ITEM_COMMENT)을 받을 회원. 보통 질문 작성자이고, 위의 경우엔 아이템 등록자다.
 *   받을 회원이 댓글 쓴 회원을 차단했거나, 아이템 댓글인데 질문 작성자가 그 아이템을 볼 수 없으면 null(알리지 않는다)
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
