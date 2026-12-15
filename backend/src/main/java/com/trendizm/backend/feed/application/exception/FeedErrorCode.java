package com.trendizm.backend.feed.application.exception;

import com.trendizm.backend.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 트렌드 피드 도메인 에러. 예: throw new BusinessException(FeedErrorCode.FEED_COLLECT_RUNNING); */
public enum FeedErrorCode implements ErrorCode {

    /**
     * 받은 클러스터 id 중 쓸 수 없는 것이 있음. 이때는 아무것도 바꾸지 않는다.
     * - 관리자 공개·비공개: 없는 클러스터
     * - 회원 클러스터 설정: 새로 넣는 클러스터가 없거나 공개 클러스터가 아님(회원은 공개 클러스터만 검색한다)
     */
    FEED_CLUSTER_NOT_FOUND(HttpStatus.BAD_REQUEST, "없는 클러스터가 들어 있습니다."),

    /** 관리자 피드 숨김·풀기: 없는 피드 */
    FEED_NOT_FOUND(HttpStatus.NOT_FOUND, "피드를 찾을 수 없습니다."),

    /** 피드 목록: type이 long·short가 아님 */
    FEED_INVALID_TYPE(HttpStatus.BAD_REQUEST, "피드 종류는 long 또는 short여야 합니다."),

    /** 관리자 피드 목록: format이 long·short가 아님 */
    FEED_INVALID_FORMAT(HttpStatus.BAD_REQUEST, "피드 형식은 long 또는 short여야 합니다."),

    /** 관리자 피드 목록: platform이 youtube·instagram·tiktok·x가 아님 */
    FEED_INVALID_PLATFORM(HttpStatus.BAD_REQUEST, "플랫폼은 youtube, instagram, tiktok, x 중 하나여야 합니다."),

    /** 관리자 피드 목록: status가 all·public·hidden이 아님 */
    FEED_INVALID_STATUS(HttpStatus.BAD_REQUEST, "상태는 all, public, hidden 중 하나여야 합니다."),

    /** 관리자 피드 목록: sort가 collected·published가 아님 */
    FEED_INVALID_SORT(HttpStatus.BAD_REQUEST, "정렬은 collected 또는 published여야 합니다."),

    /** 피드 목록: 공개 클러스터가 하나도 없음. 관리자가 아직 피드를 열지 않았다(화면은 점검 중 안내를 보여 준다) */
    FEED_NOT_OPEN(HttpStatus.SERVICE_UNAVAILABLE, "피드를 준비하고 있습니다."),

    /** 피드 목록: cursor 형식이 틀림. 커서는 앞 응답의 nextCursor를 그대로 넘긴다 */
    FEED_INVALID_CURSOR(HttpStatus.BAD_REQUEST, "커서 값이 올바르지 않습니다."),

    /** 피드 수집: 이미 실행 중인 작업이 있음. 작업은 서버에 하나만 돈다 */
    FEED_COLLECT_RUNNING(HttpStatus.CONFLICT, "피드 수집이 이미 진행 중입니다."),
    /** 전체 공개·비공개를 누른 사이 조건에 맞는 클러스터 수가 화면에서 본 수와 달라졌다(수집, 다른 관리자 등, #315 리뷰) */
    FEED_CLUSTER_LIST_CHANGED(HttpStatus.CONFLICT, "그사이 클러스터 목록이 바뀌었습니다. 목록을 다시 확인한 뒤 골라 주세요.");

    private final HttpStatus status;
    private final String message;

    FeedErrorCode(HttpStatus status, String message) {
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
