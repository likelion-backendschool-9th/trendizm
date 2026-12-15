package com.trendizm.backend.accuse.application.event;

/**
 * 신고 누적 자동 숨김(#210)이 켜져 있고, 신고를 저장한 뒤 대상의 처리 대기 신고 수가 자동 숨김 기준 수 이상이다. 신고가 커밋된 뒤 받는다.
 * accuse는 받는 쪽을 모른다. 관리자 계층(admin)이 받아 대기 신고를 "자동 숨김"으로 닫고 대상을 숨긴다.
 * 숨기면 대기 신고가 모두 닫혀 0부터 다시 센다. 같은 대상에 여러 번 나가도 먼저 처리한 쪽이 대기 신고를 닫아, 나머지는 아무 일도 하지 않는다
 */
public record AccuseAutoHideReachedEvent(String target, Long targetId, long openCount) {
}
