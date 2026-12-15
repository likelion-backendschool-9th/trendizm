package com.trendizm.backend.lookup.application.dto;

/**
 * 관리자 임베딩 채우기 결과. processed는 이번에 확인한 문서 수(텍스트가 그대로면 Gemini를 부르지 않는다).
 * nextAfterId를 다음 요청의 afterId로 넘기면 이어서 처리한다. null이면 끝까지 처리했다.
 */
public record AdminLookupEmbeddingsBackfillResponse(int processed, Long nextAfterId) {
}
