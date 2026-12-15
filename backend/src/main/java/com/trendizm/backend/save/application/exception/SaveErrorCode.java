package com.trendizm.backend.save.application.exception;

import com.trendizm.backend.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 저장 도메인 에러. 예: throw new BusinessException(SaveErrorCode.SAVE_TARGET_NOT_FOUND); */
public enum SaveErrorCode implements ErrorCode {

    /** 저장하려는 글이 없거나 숨겨진 경우 */
    SAVE_TARGET_NOT_FOUND(HttpStatus.NOT_FOUND, "저장할 글을 찾을 수 없습니다."),
    /** 내 저장 목록의 종류(type)가 item·rating·meme이 아닌 경우 */
    SAVE_INVALID_TYPE(HttpStatus.BAD_REQUEST, "없는 저장 종류입니다.");

    private final HttpStatus status;
    private final String message;

    SaveErrorCode(HttpStatus status, String message) {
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
