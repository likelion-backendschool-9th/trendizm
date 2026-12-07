package com.trendizm.backend.accuse.application.dto;

/**
 * 신고 누적 자동 숨김(#210)이 켜져 있고, 대상의 처리 대기 신고 수가 자동 숨김 기준 수에 처음 닿았다. 신고가 커밋된 뒤 받는다.
 * accuse는 받는 쪽을 모른다. 관리자 계층(admin)이 받아 대기 신고를 "자동 숨김"으로 닫고 대상을 숨긴다.
 * 거의 동시에 기준 수를 채운 신고가 둘이면 두 번 나갈 수 있다. 두 번째는 이미 숨겼고 대기 신고도 없어 아무 일도 하지 않는다
 */
public record AccuseAutoHideReachedEvent(String target, Long targetId, long openCount) {
}
