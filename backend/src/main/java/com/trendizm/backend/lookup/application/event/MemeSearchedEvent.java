package com.trendizm.backend.lookup.application.event;

/**
 * 검색창에서 밈을 검색했다(인기 검색어 집계용, #194). 검색 결과가 1건 이상일 때만 낸다(MemeController).
 * word는 문서 단어와 같은 정규화(Meme.normalizeWord)를 거친 값이다.
 * viewerId는 로그인 회원 id(비로그인이면 null), clientIp는 사용자 IP(X-Real-IP, 검사 전 원래 값, 없으면 null)
 */
public record MemeSearchedEvent(String word, Long viewerId, String clientIp) {
}
