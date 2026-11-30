package com.trendizm.backend.lookup.application.port;

import com.trendizm.backend.lookup.application.dto.MemeEmbeddingBackfillResult;

/**
 * 밈 문서의 AI 검색용 임베딩 (lookup → embedding). 임베딩할 텍스트는 단어 + 제목 + 신뢰도 상위 공개 의견 3개다.
 * 의견이 바뀌거나(MemeOpinionsChangedEvent) 문서를 숨기거나 풀면(MemeVisibilityChangedEvent) 커밋된 뒤 비동기로 다시 만든다.
 */
public interface MemeEmbeddingService {

    /** 문서의 임베딩을 지금 상태로 맞춘다. 공개·경고 문서면 저장(텍스트가 그대로면 Gemini를 부르지 않음), 숨겼거나 없으면 지운다 */
    void refresh(Long memeId);

    /**
     * 기존 문서 임베딩 채우기(관리자). id가 afterId보다 큰 공개·경고 문서를 id 순으로 최대 limit개(1~100) refresh한다.
     * AI 기능이 꺼져 있으면 MEME_EMBEDDING_DISABLED. Gemini 오류(한도 초과 등)가 나면 그 자리에서 멈추고 오류를 그대로 던진다
     */
    MemeEmbeddingBackfillResult backfill(Long afterId, int limit);
}
