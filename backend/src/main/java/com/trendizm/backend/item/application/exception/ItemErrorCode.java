package com.trendizm.backend.item.application.exception;

import com.trendizm.backend.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 트렌드 아이템 도메인 에러. 예: throw new BusinessException(ItemErrorCode.ITEM_QUESTION_NOT_FOUND); */
public enum ItemErrorCode implements ErrorCode {

    /** 없거나 관리자가 숨긴 질문 글 */
    ITEM_QUESTION_NOT_FOUND(HttpStatus.NOT_FOUND, "질문 글을 찾을 수 없습니다."),
    /** 없거나 삭제됐거나, 숨긴 질문 글의 댓글 */
    ITEM_COMMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "댓글을 찾을 수 없습니다."),
    /** 다른 사람이 쓴 댓글을 수정·삭제하려고 한 경우 */
    ITEM_COMMENT_FORBIDDEN(HttpStatus.FORBIDDEN, "내가 쓴 댓글만 수정·삭제할 수 있습니다."),
    /** 없거나 관리자가 숨긴 추천 아이템, 숨긴 질문 글의 추천 아이템 */
    ITEM_RECOMMENDATION_NOT_FOUND(HttpStatus.NOT_FOUND, "추천 아이템을 찾을 수 없습니다."),
    /** 다른 글의 댓글이거나 대댓글에 답글을 달려고 한 경우 */
    ITEM_INVALID_PARENT_COMMENT(HttpStatus.BAD_REQUEST, "답글을 달 수 없는 댓글입니다."),
    /** 열람하지 않았고 등록하지도 않은 추천 아이템에 댓글을 단 경우 */
    ITEM_COMMENT_ITEM_LOCKED(HttpStatus.FORBIDDEN, "열어 본 추천 아이템에만 댓글을 달 수 있습니다."),
    /** 없는 카테고리 slug */
    ITEM_INVALID_CATEGORY(HttpStatus.BAD_REQUEST, "없는 카테고리입니다."),

    /**
     * 관리자 질문 글 목록의 상태 필터가 all, public, hidden, accused가 아님.
     * accused(신고 접수)는 관리자 API(admin)가 먼저 처리해 item에는 넘어오지 않지만, API를 부르는 쪽이 보내는 값이라 메시지에 적는다
     */
    ITEM_INVALID_STATUS_FILTER(HttpStatus.BAD_REQUEST, "질문 글 상태는 all, public, hidden, accused 중 하나여야 합니다."),
    /** 없는 광고 표시 slug (ItemAdDisclosure 참고) */
    ITEM_INVALID_AD_DISCLOSURE(HttpStatus.BAD_REQUEST, "없는 광고 표시입니다."),
    /** 해당 없음을 다른 광고 표시와 함께 고른 경우 */
    ITEM_AD_DISCLOSURE_CONFLICT(HttpStatus.BAD_REQUEST, "해당 없음은 다른 항목과 함께 고를 수 없습니다."),
    /** 없는 정렬 slug. 댓글은 latest·likes, 질문 목록은 latest·oldest·recommendations·likes */
    ITEM_INVALID_SORT(HttpStatus.BAD_REQUEST, "없는 정렬 방식입니다."),
    /** 목록 필터의 대분류와 소분류가 서로 맞지 않는 경우 */
    ITEM_CATEGORY_MISMATCH(HttpStatus.BAD_REQUEST, "대분류와 소분류가 맞지 않습니다."),
    /** 잠금 해제하지 않은 추천 아이템에 "추천해요"를 누른 경우 */
    ITEM_LIKE_NOT_UNLOCKED(HttpStatus.FORBIDDEN, "열어 본 아이템만 추천할 수 있습니다."),
    /** 내가 등록한 추천 아이템에 "추천해요"를 누른 경우 */
    ITEM_LIKE_OWN_ITEM(HttpStatus.BAD_REQUEST, "내가 등록한 아이템은 추천할 수 없습니다."),
    /** 잠금 해제하지 않은 추천 아이템을 신고한 경우 (내용을 보지 않고 신고할 수 없다) */
    ITEM_ACCUSE_NOT_UNLOCKED(HttpStatus.FORBIDDEN, "열어 본 아이템만 신고할 수 있습니다."),
    /** 내 질문 글에 "좋아요"를 누른 경우 */
    ITEM_QUESTION_LIKE_OWN_QUESTION(HttpStatus.BAD_REQUEST, "내 질문에는 좋아요를 누를 수 없습니다."),
    /** 질문자가 아닌 회원이 해결 표시를 바꾸려는 경우 */
    ITEM_SOLVE_FORBIDDEN(HttpStatus.FORBIDDEN, "질문한 사람만 해결 상태를 바꿀 수 있습니다."),
    /** 내 글에서 작성자 차단을 누른 경우 */
    ITEM_BLOCK_SELF(HttpStatus.BAD_REQUEST, "나를 차단할 수 없습니다."),
    /** 없거나 남의 차단을 풀려는 경우 */
    ITEM_BLOCK_NOT_FOUND(HttpStatus.NOT_FOUND, "차단 내역을 찾을 수 없습니다.");

    private final HttpStatus status;
    private final String message;

    ItemErrorCode(HttpStatus status, String message) {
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
