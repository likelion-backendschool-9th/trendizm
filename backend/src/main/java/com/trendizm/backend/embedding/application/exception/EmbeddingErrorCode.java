package com.trendizm.backend.embedding.application.exception;

import com.trendizm.backend.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 임베딩 도메인 에러. 예: throw new BusinessException(EmbeddingErrorCode.EMBEDDING_RATE_LIMITED); */
public enum EmbeddingErrorCode implements ErrorCode {

    /** AI 기능이 꺼져 있거나(trendizm.ai.enabled=false) API 키가 없음 */
    EMBEDDING_DISABLED(HttpStatus.SERVICE_UNAVAILABLE, "지금은 AI 기능을 쓸 수 없습니다."),

    /** Gemini 사용 한도를 넘음(429) */
    EMBEDDING_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "AI 사용량이 많습니다. 잠시 후 다시 시도해 주세요."),

    /** Gemini 호출 실패(응답 오류, 연결 실패, 예상과 다른 응답) */
    EMBEDDING_FAILED(HttpStatus.BAD_GATEWAY, "AI 요청에 실패했습니다. 잠시 후 다시 시도해 주세요.");

    private final HttpStatus status;
    private final String message;

    EmbeddingErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }
}
