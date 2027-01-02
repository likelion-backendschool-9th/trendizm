package com.trendizm.backend.lookup.application.exception;

import com.trendizm.backend.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 밈 검색 도메인 에러. 예: throw new BusinessException(MemeErrorCode.MEME_NOT_FOUND); */
public enum MemeErrorCode implements ErrorCode {

    /** 문서가 없거나 숨김 상태. 숨김 문서도 없는 문서와 같은 응답을 준다 */
    MEME_NOT_FOUND(HttpStatus.NOT_FOUND, "밈 문서를 찾을 수 없습니다."),

    /** 보이지 않는 문자(폭 없는 공백, 한글 채움 문자 등)만 있어서 normalizeWord로 바꾸면 빈 단어 */
    MEME_WORD_BLANK(HttpStatus.BAD_REQUEST, "단어를 입력해 주세요."),

    /** 의견이 없거나 그 의견의 문서가 숨김 상태 */
    MEME_INTERPRETATION_NOT_FOUND(HttpStatus.NOT_FOUND, "의견을 찾을 수 없습니다."),

    /** 다른 사람의 의견을 수정·삭제하려고 한 경우 */
    MEME_INTERPRETATION_FORBIDDEN(HttpStatus.FORBIDDEN, "내가 쓴 의견만 수정·삭제할 수 있습니다."),

    /** 다른 사람의 투표·댓글이나 신고가 있는 의견, 신고된 문서의 마지막 의견 */
    MEME_INTERPRETATION_NOT_DELETABLE(HttpStatus.CONFLICT, "다른 사람이 반응한 의견은 삭제할 수 없습니다. 수정은 할 수 있습니다."),

    /** 다른 사람이 만든 문서를 삭제하려고 한 경우 */
    MEME_FORBIDDEN(HttpStatus.FORBIDDEN, "내가 만든 문서만 삭제할 수 있습니다."),

    /** 다른 사람의 의견이나 반응, 신고가 있는 문서 */
    MEME_NOT_DELETABLE(HttpStatus.CONFLICT, "다른 사람이 의견을 쓰거나 반응한 문서는 삭제할 수 없습니다."),

    /** 투표 종류가 agree, disagree가 아님 */
    MEME_INVALID_VOTE_TYPE(HttpStatus.BAD_REQUEST, "투표 종류는 agree 또는 disagree여야 합니다."),

    /** 정렬이 정해진 값이 아님. 의견 목록은 trust·latest, 문서 목록은 latest·opinions */
    MEME_INVALID_SORT(HttpStatus.BAD_REQUEST, "지원하지 않는 정렬입니다."),

    /** 문서 목록: site가 all, youtube, instagram, tiktok, threads, x, other가 아님 */
    MEME_INVALID_SITE(HttpStatus.BAD_REQUEST, "지원하지 않는 사이트입니다."),

    /** 댓글이 없거나, 삭제됐거나, 그 댓글의 문서가 숨김 상태 */
    MEME_COMMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "댓글을 찾을 수 없습니다."),

    /** 다른 의견의 댓글이거나, 대댓글·삭제된 댓글에 답글을 달려고 한 경우 */
    MEME_INVALID_PARENT_COMMENT(HttpStatus.BAD_REQUEST, "답글을 달 수 없는 댓글입니다."),

    /** 다른 사람의 댓글을 수정·삭제하려고 한 경우 */
    MEME_COMMENT_FORBIDDEN(HttpStatus.FORBIDDEN, "내가 쓴 댓글만 수정·삭제할 수 있습니다."),

    /** normalizeWord로 바꾼 단어가 word 칼럼 길이(100자)를 넘음. 예: "İ"는 소문자로 바꾸면 2글자가 된다 */
    MEME_WORD_TOO_LONG(HttpStatus.BAD_REQUEST, "단어가 너무 깁니다. 100자 이하로 입력해 주세요."),

    /** 정규화한 출처 주소가 허용 길이(Meme.MAX_SOURCE_URL_LENGTH, 2000자)를 넘음. 예: http를 https로 바꾸면 한 글자 늘어난다 */
    MEME_SOURCE_URL_TOO_LONG(HttpStatus.BAD_REQUEST, "출처 주소가 너무 깁니다."),

    /** 같은 단어·출처의 문서를 다른 요청이 만드는 중이라 잠금(MemeSourceLock)을 기다린 시간이 넘음. 다시 시도하면 만들어진 문서에 의견이 붙는다 */
    MEME_SOURCE_BUSY(HttpStatus.CONFLICT, "같은 단어·출처의 문서를 만드는 중입니다. 잠시 뒤 다시 시도해 주세요."),

    /** 관리자 단어 경고: status가 public·warned가 아님 */
    MEME_INVALID_WORD_STATUS(HttpStatus.BAD_REQUEST, "단어 상태는 public, warned 중 하나여야 합니다."),

    /** 관리자 문서 목록: status가 all·visible·hidden이 아님 */
    MEME_INVALID_STATUS_FILTER(HttpStatus.BAD_REQUEST, "문서 상태는 all, visible, hidden 중 하나여야 합니다."),

    /** 관리자 숨김·삭제: 사유가 없거나 sexual, hate, ad, false_info, etc가 아님 */
    MEME_INVALID_MODERATION_REASON(HttpStatus.BAD_REQUEST, "처리 사유는 sexual, hate, ad, false_info, etc 중 하나여야 합니다."),

    /** 관리자 임베딩 채우기: AI 기능이 꺼져 있음(TRENDIZM_AI_ENABLED가 false이거나 Gemini API 키가 없음) */
    MEME_EMBEDDING_DISABLED(HttpStatus.SERVICE_UNAVAILABLE, "AI 기능이 꺼져 있어 임베딩을 채울 수 없습니다."),

    /** 관리자 임베딩 채우기: 임베딩 작업 대기열이 가득 찼거나 서버가 꺼지는 중이라 작업이 취소됨 */
    MEME_EMBEDDING_BUSY(HttpStatus.SERVICE_UNAVAILABLE, "임베딩 작업이 밀려 있습니다. 잠시 후 다시 시도해 주세요.");

    private final HttpStatus status;
    private final String message;

    MemeErrorCode(HttpStatus status, String message) {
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
