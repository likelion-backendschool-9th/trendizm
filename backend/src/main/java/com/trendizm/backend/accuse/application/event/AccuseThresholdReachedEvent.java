package com.trendizm.backend.accuse.application.event;

/**
 * 대상의 처리 대기 신고 수가 기준 수(trendizm.accuse.threshold)에 처음 닿았다. 신고가 커밋된 뒤 받는다(@TransactionalEventListener).
 * 어느 도메인의 신고든 같은 이벤트가 나가고, target(대상 테이블 이름 상수, 예: "memes")으로 구분한다.
 * 관리자가 처리해 신고가 닫히면 다시 0부터 세므로, 다시 기준 수에 닿으면 또 발행된다.
 * 거의 동시에 기준 수를 채운 신고가 둘이면 두 번 나갈 수 있다(잠금 없이 허용한다. 받는 쪽은 관리자 알림 정도라 중복돼도 해가 없다).
 * accuse는 받는 쪽을 모른다. 관리자 알림은 알림 도메인이 이 이벤트를 받아 만든다.
 */
public record AccuseThresholdReachedEvent(
        String target,
        Long targetId,
        /** 신고받은 회원 id (대상 글의 작성자). 모르면 null */
        Long targetUserId,
        long openCount
) {
}
