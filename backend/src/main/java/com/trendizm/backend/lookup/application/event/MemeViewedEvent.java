package com.trendizm.backend.lookup.application.event;

/**
 * 로그인 회원이 밈 문서를 봤다(최근 본 밈, #194). 검색 결과 화면은 고른 문서의 의견 목록 첫 페이지를 부르므로 그때 낸다
 * (문서 단건 조회는 화면이 늘 부르지 않는다). 다음 페이지를 넘길 때는 내지 않는다
 */
public record MemeViewedEvent(Long memeId, Long viewerId) {
}
