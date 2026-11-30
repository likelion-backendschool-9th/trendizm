package com.trendizm.backend.embedding.domain.enums;

/**
 * 임베딩 용도. Gemini는 저장할 글과 검색 질문을 다르게 임베딩해야 검색이 잘 된다(taskType).
 * DOCUMENT: 저장할 글 (RETRIEVAL_DOCUMENT), QUERY: 검색 질문 (RETRIEVAL_QUERY)
 */
public enum EmbeddingTask {
    DOCUMENT,
    QUERY
}
