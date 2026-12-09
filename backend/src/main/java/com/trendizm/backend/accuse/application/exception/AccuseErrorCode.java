package com.trendizm.backend.accuse.application.exception;

import com.trendizm.backend.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 신고 도메인 에러. 예: throw new BusinessException(AccuseErrorCode.ACCUSE_ALREADY_EXISTS); */
public enum AccuseErrorCode implements ErrorCode {

    /** 신고 사유가 sexual, hate, ad, false_info, etc가 아님 */
    ACCUSE_INVALID_REASON(HttpStatus.BAD_REQUEST, "신고 사유는 sexual, hate, ad, false_info, etc 중 하나여야 합니다."),

    /** 자기가 쓴 글(대상의 작성자 = 신고한 회원)을 신고함 */
    ACCUSE_OWN_TARGET(HttpStatus.BAD_REQUEST, "내가 쓴 글은 신고할 수 없습니다."),

    /** 신고 내용에 제어 문자(NULL 문자 등, 줄바꿈·탭 제외)가 들어 있음 */
    ACCUSE_DESCRIPTION_INVALID(HttpStatus.BAD_REQUEST, "신고 내용에 쓸 수 없는 문자가 들어 있습니다."),

    /** 사유가 기타인데 신고 내용이 비어 있음 */
    ACCUSE_DESCRIPTION_REQUIRED(HttpStatus.BAD_REQUEST, "기타 사유로 신고할 때는 신고 내용을 입력해 주세요."),

    /** 신고 내용이 description 칼럼 길이(500자)를 넘음 */
    ACCUSE_DESCRIPTION_TOO_LONG(HttpStatus.BAD_REQUEST, "신고 내용은 500자 이하여야 합니다."),

    /** 같은 사람이 같은 대상을 이미 신고함. 처리된 뒤에도 다시 신고할 수 없다 */
    ACCUSE_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 신고한 대상입니다."),

    /** 신고 누적 자동 숨김 기준 수가 허용 범위(3~100) 밖 */
    ACCUSE_INVALID_AUTO_HIDE_THRESHOLD(HttpStatus.BAD_REQUEST, "자동 숨김 기준은 3에서 100 사이여야 합니다.");

    private final HttpStatus status;
    private final String message;

    AccuseErrorCode(HttpStatus status, String message) {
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
