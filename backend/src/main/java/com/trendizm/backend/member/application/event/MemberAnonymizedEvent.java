package com.trendizm.backend.member.application.event;

/**
 * 탈퇴 30일이 지난 회원의 개인정보를 익명값으로 바꿨다. 본인만 보던 자료를 가진 도메인이 받아서 지운다(예: 챗봇 대화).
 * 익명화와 같은 트랜잭션 안에서 발행한다. 받는 쪽은 @EventListener로 바로 처리한다. 실패하면 이 회원의 익명화도 취소되고 다음 실행에서 다시 시도된다.
 * 커밋 뒤에 처리하면(@TransactionalEventListener) 실패했을 때 이벤트가 다시 오지 않아 자료가 계속 남는다
 */
public record MemberAnonymizedEvent(Long memberId) {
}
