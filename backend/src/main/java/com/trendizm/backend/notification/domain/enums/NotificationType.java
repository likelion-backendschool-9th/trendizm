package com.trendizm.backend.notification.domain.enums;

import java.util.Locale;

/**
 * 알림 종류 (11.1). 종류를 늘릴 때는 여기에 한 줄 추가하고, 이벤트를 받는 리스너(adapter/in/event)와
 * 화면 문구(NotificationsResponse.message)를 함께 고친다.
 */
public enum NotificationType {

    /** 내 해석에 동의 투표가 달림. 같은 해석의 안 읽은 알림이 있으면 새로 만들지 않고 그 알림의 동의 수를 고친다 */
    MEME_VOTE(true),

    /** 내가 등록한 밈 문서에 다른 사람이 새 해석을 씀 */
    MEME_INTERPRETATION(false),

    /** 관리자가 내가 등록한 밈 문서를 숨김. subject는 사유 이름(예: "혐오·비하") */
    MEME_HIDDEN(false),

    /** 관리자가 내 해석을 숨김. subject는 사유 이름 */
    INTERPRETATION_HIDDEN(false),

    /** 관리자가 내 댓글·대댓글(밈·아이템)을 삭제함. subject는 사유 이름 */
    COMMENT_DELETED(false),
    /** 내 질문 글에 다른 사람이 추천 아이템을 등록함. subject는 질문 제목(추천 아이템 이름은 잠긴 값이라 넣지 않는다) */
    ITEM_RECOMMENDATION(false),
    /** 내 질문 글에 다른 사람이 댓글·답글을 씀, 또는 내가 등록한 추천 아이템에 댓글이 달림. subject는 질문 제목 */
    ITEM_COMMENT(false),
    /** 내 아이템 댓글에 다른 사람이 답글을 씀. subject는 질문 제목 */
    ITEM_REPLY(false),
    /** 다른 회원이 내 추천 아이템을 처음 열어 포인트를 받음. subject는 질문 제목, event_count는 받은 포인트 */
    ITEM_UNLOCKED(false),
    /** 관리자가 내 아이템 질문 글을 숨김. subject는 사유 이름 */
    ITEM_QUESTION_HIDDEN(false),
    /** 관리자가 내 추천 아이템을 숨김. subject는 사유 이름 */
    ITEM_RECOMMENDATION_HIDDEN(false),
    /** 관리자가 내 평점 후기를 숨김. subject는 사유 이름 */
    RATING_REVIEW_HIDDEN(false),

    /** 관리자에게: 한 대상의 처리 대기 신고가 기준 수에 닿음. subject는 대상 이름(예: "해석"), event_count는 신고 수 */
    ACCUSE_REACHED(false),

    /** 관리자에게: 신고 누적 자동 숨김으로 글이 숨겨짐(#215). subject는 대상 이름(예: "밈 문서"), event_count는 닫은 신고 수 */
    ACCUSE_AUTO_HIDDEN(false);

    private final boolean grouped;

    NotificationType(boolean grouped) {
        this.grouped = grouped;
    }

    /** 같은 해석의 안 읽은 알림 하나로 묶는 종류인지 */
    public boolean isGrouped() {
        return grouped;
    }

    /** 응답에 쓰는 값. 예: MEME_VOTE → "meme-vote" */
    public String slug() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
