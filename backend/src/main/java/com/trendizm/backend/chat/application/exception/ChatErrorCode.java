package com.trendizm.backend.chat.application.exception;

import com.trendizm.backend.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 챗봇 도메인 에러. 예: throw new BusinessException(ChatErrorCode.CHAT_CONVERSATION_NOT_FOUND); */
public enum ChatErrorCode implements ErrorCode {

    /** 대화가 없거나 다른 회원의 대화. 남의 대화가 있는지 알 수 없게 둘 다 404로 응답한다 */
    CHAT_CONVERSATION_NOT_FOUND(HttpStatus.NOT_FOUND, "대화를 찾을 수 없습니다.");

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
