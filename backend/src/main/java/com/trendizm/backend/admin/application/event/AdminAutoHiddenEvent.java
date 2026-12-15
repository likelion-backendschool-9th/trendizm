package com.trendizm.backend.admin.application.event;

/**
 * 신고 누적 자동 숨김(#210)으로 글을 실제로 숨겼다. 관리자 알림을 보낼 때 쓴다(#215). 커밋된 뒤 받는다(@TransactionalEventListener).
 * 작성자 알림은 숨김 처리(changeVisibility)가 따로 보내므로 이 이벤트로 보내지 않는다(두 번 가지 않게).
 * - target, targetId: 대상 테이블 이름(memes, meme_interpretations, item_questions, items, ratings)과 id
 * - closedCount: 이번 자동 숨김으로 닫은 대기 신고 수
 */
public record AdminAutoHiddenEvent(
        String target,
        Long targetId,
        int closedCount
) {
}
