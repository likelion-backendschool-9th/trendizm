package com.trendizm.backend.chat.application.exception;

import com.trendizm.backend.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 챗봇 도메인 에러. 예: throw new BusinessException(ChatErrorCode.CHAT_CONVERSATION_NOT_FOUND); */
public enum ChatErrorCode implements ErrorCode {

    /** 대화가 없거나 다른 회원의 대화. 남의 대화가 있는지 알 수 없게 둘 다 404로 응답한다 */
    CHAT_CONVERSATION_NOT_FOUND(HttpStatus.NOT_FOUND, "대화를 찾을 수 없습니다."),

    /** AI 기능이 꺼져 있거나(TRENDIZM_AI_ENABLED) Gemini API 키가 없음 */
    CHAT_DISABLED(HttpStatus.SERVICE_UNAVAILABLE, "지금은 AI를 쓸 수 없습니다."),

    /** 같은 회원의 다른 답변을 만드는 중(다른 탭 등) */
    CHAT_ANSWER_IN_PROGRESS(HttpStatus.CONFLICT, "답변을 만드는 중입니다. 끝난 뒤 다시 질문해 주세요."),

    /** 하루 질문 수를 다 씀. 한국 시간 자정에 다시 채워진다 */
    CHAT_DAILY_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "오늘 질문할 수 있는 횟수를 모두 썼습니다. 내일 다시 질문해 주세요."),

    /**
     * 서버 전체 하루 AI 호출 수(trendizm.chat.global-daily-limit)를 다 씀. Gemini 하루 한도에 맞춘 것이라
     * 태평양 시간 자정(한국 오후 4~5시)에 다시 채워진다. 그 시각은 바뀔 수 있어 문구에는 적지 않는다
     */
    CHAT_SERVICE_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "오늘 받을 수 있는 AI 질문이 모두 찼습니다. 나중에 다시 질문해 주세요."),

    /** 서버 전체에서 동시에 만드는 답변이 너무 많거나 서버가 꺼지는 중 */
    CHAT_BUSY(HttpStatus.SERVICE_UNAVAILABLE, "질문이 몰리고 있습니다. 잠시 후 다시 시도해 주세요."),

    /** 회원이 답변을 정지해서 저장하지 않음 */
    CHAT_ANSWER_CANCELED(HttpStatus.CONFLICT, "답변을 멈췄습니다."),

    /** Gemini 사용 한도를 넘음(429) */
    CHAT_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "AI 사용량이 많습니다. 잠시 후 다시 시도해 주세요."),

    /** Gemini가 안전 정책 등으로 답변을 막음 */
    CHAT_ANSWER_BLOCKED(HttpStatus.UNPROCESSABLE_CONTENT, "이 질문에는 답변할 수 없습니다."),

    /** Gemini 호출 실패(응답 오류, 연결 끊김, 시간 초과) */
    CHAT_ANSWER_FAILED(HttpStatus.BAD_GATEWAY, "답변을 만들지 못했습니다. 잠시 후 다시 시도해 주세요.");

    private final HttpStatus status;
    private final String message;

    ChatErrorCode(HttpStatus status, String message) {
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
