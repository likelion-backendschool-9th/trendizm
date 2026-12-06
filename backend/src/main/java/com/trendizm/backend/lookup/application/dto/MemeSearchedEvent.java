package com.trendizm.backend.lookup.application.dto;

/**
 * 검색창에서 밈을 검색했다(인기 검색어 집계·활동 기록용, #194). 검색 결과가 없어도 낸다.
 * word는 문서 단어와 같은 정규화(Meme.normalizeWord)를 거친 값이다.
 * viewerId는 로그인 회원 id(비로그인이면 null), visitorId는 Next가 넘겨준 익명 방문자 id(X-Visitor-Id, 검사 전 원래 값, 없으면 null)
 */
public record MemeSearchedEvent(String word, Long viewerId, String visitorId) {
}
