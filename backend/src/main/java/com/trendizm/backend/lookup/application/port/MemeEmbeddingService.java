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
     * 이벤트 처리와 같은 임베딩 전용 스레드에서 문서마다 차례로 처리하고, 끝날 때까지 기다린다(같은 문서를 동시에 다루지 않게).
     * AI 기능이 꺼져 있으면 MEME_EMBEDDING_DISABLED. Gemini 오류(한도 초과 등)가 나면 그 자리에서 멈추고 오류를 그대로 던진다.
     * 대기열이 가득 찼거나 서버가 꺼지는 중이면 MEME_EMBEDDING_BUSY
     */
    MemeEmbeddingBackfillResult backfill(Long afterId, int limit);
}
