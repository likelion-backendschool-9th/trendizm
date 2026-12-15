package com.trendizm.backend.embedding.application.port.out.external;

import com.trendizm.backend.embedding.domain.enums.EmbeddingTask;

/** 텍스트를 벡터로 바꾼다. 구현체는 adapter/out/ai/GeminiEmbeddingGenerator */
public interface EmbeddingGenerator {

    /** API 키가 있어 호출할 수 있는지 */
    boolean isConfigured();

    /** 지금 쓰는 모델 이름. 저장한 임베딩과 모델이 다르면 다시 만든다 */
    String model();

    /**
     * 벡터 길이는 설정한 차원(기본 768)이다. 키가 없으면 EMBEDDING_DISABLED, 한도 초과면 EMBEDDING_RATE_LIMITED,
     * 그 밖의 실패는 EMBEDDING_FAILED
     */
    float[] embed(String text, EmbeddingTask task);
}
