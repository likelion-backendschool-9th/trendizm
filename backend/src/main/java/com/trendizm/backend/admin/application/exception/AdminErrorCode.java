package com.trendizm.backend.admin.application.exception;

import com.trendizm.backend.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 관리자 도메인 에러. 예: throw new BusinessException(AdminErrorCode.ADMIN_INVALID_ACCUSE_TYPE); */
public enum AdminErrorCode implements ErrorCode {

    /** 신고 대상 종류(type)가 없거나 정해진 값이 아님 */
    ADMIN_INVALID_ACCUSE_TYPE(HttpStatus.BAD_REQUEST,
            "신고 대상 종류는 memes, meme-interpretations, meme-comments, item-questions, item-recommendations, "
                    + "item-comments, rating-reviews 중에서 골라야 합니다."),

    /** 신고 목록 보기(status)가 open·closed가 아님 */
    ADMIN_INVALID_ACCUSE_STATUS(HttpStatus.BAD_REQUEST, "신고 상태는 open, closed 중 하나여야 합니다."),

    /** 기각: 그 대상에 처리 대기 중인 신고가 없음 (이미 처리됐거나 신고가 없는 대상) */
    ADMIN_ACCUSE_NOT_FOUND(HttpStatus.NOT_FOUND, "처리 대기 중인 신고가 없습니다."),

    /** 자동 숨김 확정: 그 대상에 AUTO_HIDDEN으로 닫힌 신고가 없음 (없거나 이미 확정함) */
    ADMIN_ACCUSE_NOT_AUTO_HIDDEN(HttpStatus.NOT_FOUND, "자동 숨김으로 처리된 신고가 없습니다."),

    /** 자동 숨김 확정: 그 글이 지금 숨김 상태가 아님 (다른 관리자가 숨김을 풀었거나 글이 지워짐) */
    ADMIN_AUTO_HIDE_TARGET_NOT_HIDDEN(HttpStatus.CONFLICT, "숨김 상태가 아닌 글은 확정할 수 없습니다. 목록을 새로고침해 주세요."),

    /** 숨기거나 지울 때 사유가 없거나 정해진 값이 아님 */
    ADMIN_INVALID_MODERATION_REASON(HttpStatus.BAD_REQUEST, "사유는 sexual, hate, ad, false_info, etc 중 하나여야 합니다."),

    /** 처리할 대상(문서 등)을 찾을 수 없음 */
    ADMIN_TARGET_NOT_FOUND(HttpStatus.NOT_FOUND, "처리할 대상을 찾을 수 없습니다."),

    /** 그 대상 종류에는 없는 처리 (예: 댓글 숨김, 질문 글 삭제) */
    ADMIN_ACTION_NOT_SUPPORTED(HttpStatus.BAD_REQUEST, "이 대상에는 할 수 없는 처리입니다."),

    /** 회원 활동 종류(kind)가 없거나 정해진 값이 아님 */
    ADMIN_INVALID_ACTIVITY_KIND(HttpStatus.BAD_REQUEST,
            "활동 종류는 meme-opinion, meme-comment, item-question, item-recommendation, item-comment, "
                    + "rating-review 중 하나여야 합니다.");

    private final HttpStatus status;
    private final String message;

    AdminErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String message() {
        return message;
    }

    @Override
    public String code() {
        return name();
    }
}
