package com.trendizm.backend.admin.application.event;

/**
 * 관리자가 아이템·평점의 글을 숨기거나 댓글을 지웠다. 작성자에게 알림을 보낼 때 쓴다. 커밋된 뒤 받는다(@TransactionalEventListener).
 * 밈은 lookup이 MemeContentModeratedEvent를 발행하고, 아이템·평점은 사유를 아는 admin이 발행한다(item·rating은 사유를 받지 않는다).
 * - target, targetId: 대상 테이블 이름(item_questions, items, item_comments, ratings)과 id
 * - authorId: 알림 받을 회원(대상을 쓴 회원)
 * - action: hidden(질문 글·추천 아이템·평점 후기 숨김), deleted(아이템 댓글 삭제)
 * - reason, reasonLabel: 관리자가 고른 사유 slug와 화면 이름. 예: "hate", "혐오·비하"
 * 실제로 숨김·삭제 상태가 바뀔 때만 발행한다. 숨김 해제는 알리지 않는다.
 */
public record AdminContentModeratedEvent(
        String target,
        Long targetId,
        Long authorId,
        String action,
        String reason,
        String reasonLabel
) {
}
