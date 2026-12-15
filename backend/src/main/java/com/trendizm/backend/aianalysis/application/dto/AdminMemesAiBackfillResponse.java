package com.trendizm.backend.aianalysis.application.dto;

/**
 * 관리자 기존 문서 검토 채우기 결과. queued는 이번에 검토 대기열에 넣은 문서 수(이미 검토한 문서는 넣지 않는다).
 * 실제 검토는 하루 몫(기본 50번) 안에서 하고, 남은 문서는 대기로 두었다가 새벽 스케줄러가 이어서 한다.
 * nextAfterId를 다음 요청의 afterId로 넘기면 이어서 넣는다. null이면 끝까지 넣었다
 */
public record AdminMemesAiBackfillResponse(int queued, Long nextAfterId) {
}
