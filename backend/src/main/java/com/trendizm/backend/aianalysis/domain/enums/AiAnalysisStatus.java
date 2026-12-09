package com.trendizm.backend.aianalysis.domain.enums;

/**
 * AI 검토 상태.
 * - PENDING: 검토할 글이 있지만 아직 결과가 없다(하루 몫을 다 썼거나 한도 초과). 새벽 스케줄러가 이어서 검토한다
 * - DONE: 지금 글(content_hash)로 검토를 마쳤다
 * - FAILED: 검토하다 실패했다(응답을 읽지 못함 등). 새벽 스케줄러가 한 번 더 시도한다
 */
public enum AiAnalysisStatus {
    PENDING,
    DONE,
    FAILED
}
