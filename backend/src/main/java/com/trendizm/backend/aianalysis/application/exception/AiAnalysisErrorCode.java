package com.trendizm.backend.aianalysis.application.exception;

import com.trendizm.backend.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** AI 판단 보조 에러. 예: throw new BusinessException(AiAnalysisErrorCode.AI_ANALYSIS_NOT_FOUND); */
public enum AiAnalysisErrorCode implements ErrorCode {

    /** AI 기능이 꺼져 있거나(trendizm.ai.enabled=false) API 키가 없음 */
    AI_ANALYSIS_DISABLED(HttpStatus.SERVICE_UNAVAILABLE, "지금은 AI 기능을 쓸 수 없습니다."),

    /** AI가 표시한 결과가 없는 문서에 "AI 표시 지우기"를 요청함 */
    AI_ANALYSIS_NOT_FOUND(HttpStatus.NOT_FOUND, "AI가 표시한 결과가 없는 문서입니다."),

    /** Gemini 사용 한도를 넘음(429). 검토를 대기로 두고 나중에 다시 한다 */
    AI_ANALYSIS_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "AI 사용량이 많습니다. 잠시 후 다시 시도해 주세요."),

    /** Gemini 호출 실패(응답 오류, 연결 실패, 읽을 수 없는 응답) */
    AI_ANALYSIS_FAILED(HttpStatus.BAD_GATEWAY, "AI 요청에 실패했습니다. 잠시 후 다시 시도해 주세요."),

    /** 검토 대기열이 가득 차서 채우기 요청을 받지 못함 */
    AI_ANALYSIS_BUSY(HttpStatus.SERVICE_UNAVAILABLE, "검토할 문서가 많습니다. 잠시 후 다시 시도해 주세요.");

    private final HttpStatus status;
    private final String message;

    AiAnalysisErrorCode(HttpStatus status, String message) {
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
