package com.trendizm.backend.lookup.application.event;

/**
 * 관리자가 작성자의 글을 숨기거나 지웠다. 작성자에게 알림을 보낼 때 쓴다. 커밋된 뒤 받는다(@TransactionalEventListener).
 * - target, targetId: 대상 테이블 이름 상수(memes, meme_interpretations, meme_comments)와 id
 * - authorId: 알림 받을 회원 (문서는 처음 만든 회원). 작성자를 모르면 발행하지 않는다
 * - memeId: 대상이 속한 문서. 알림을 눌렀을 때 이동할 곳을 만들 때 쓴다 (숨긴 문서면 열리지 않는다)
 * - action: hidden(문서·의견 숨김), deleted(댓글·대댓글 삭제)
 * - reason, reasonLabel: 관리자가 고른 사유 slug와 화면 이름. 예: "hate", "혐오·비하"
 * 실제로 숨김·삭제 상태가 바뀔 때만 발행한다. 숨김 해제와 단어 경고는 알리지 않는다.
 */
public record MemeContentModeratedEvent(
        String target,
        Long targetId,
        Long authorId,
        Long memeId,
        String action,
        String reason,
        String reasonLabel
) {
}
