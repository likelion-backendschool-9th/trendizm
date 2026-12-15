package com.trendizm.backend.embedding.application.dto;

/** 질문과 가까운 대상 하나. similarity는 코사인 유사도(1에 가까울수록 비슷하다) */
public record EmbeddingMatchResponse(Long targetId, double similarity) {
}
