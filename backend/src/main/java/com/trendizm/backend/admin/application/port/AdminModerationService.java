package com.trendizm.backend.admin.application.port;

/**
 * 관리자의 대상 처리(숨김·경고·삭제·광고 표시). 대상 종류에 맞는 도메인 in 포트를 부르고,
 * 처리하면 그 도메인이 대상의 처리 대기 신고를 닫는다(숨김 해제·경고 풀기·광고 표시 해제는 신고를 닫지 않는다).
 * 그 종류에 없는 처리면 ADMIN_ACTION_NOT_SUPPORTED, type이 잘못되면 ADMIN_INVALID_ACCUSE_TYPE.
 * 대상이 없을 때 등 도메인의 실패는 그 도메인의 에러 코드로 나간다(예: MEME_NOT_FOUND).
 */
public interface AdminModerationService {

    /**
     * 숨기기(hidden = true)·숨김 해제(false). 밈 문서·의견, 질문 글, 추천 아이템, 평점 후기만 된다(댓글은 삭제로 처리).
     * 숨길 때는 reason(sexual, hate, ad, false_info, etc)이 필수다. 없거나 다른 값이면 ADMIN_INVALID_MODERATION_REASON.
     * 밈은 사유를 작성자 알림에 쓰고, 나머지는 아직 알림이 없어 검사만 한다
     */
    void changeVisibility(String type, Long targetId, boolean hidden, String reason);

    /** 밈 문서의 단어에 경고 걸기(warned = true)·풀기(false). 같은 단어의 문서 전체가 바뀐다. 문서가 없으면 ADMIN_TARGET_NOT_FOUND */
    void changeWarning(Long memeId, boolean warned);

    /** 댓글 삭제. 밈 댓글·아이템 댓글만 된다. reason은 changeVisibility와 같이 필수다.
     * 작성자가 이미 지운 댓글이면 남은 대기 신고만 닫고 알림은 보내지 않는다 */
    void deleteComment(String type, Long commentId, String reason);

    /** 추천 아이템을 운영자 확인 광고로 표시(marked = true)·표시 해제(false) */
    void changeAdminAd(Long itemId, boolean marked);

    /**
     * 신고 누적 자동 숨김(#210). target은 대상 테이블 이름(예: "memes")이다.
     * 그 대상의 처리 대기 신고를 "자동 숨김"으로 닫은 뒤 사유 "신고 누적"으로 숨긴다(작성자에게 기존 숨김 알림이 간다).
     * 숨김이 있는 대상(밈 문서·밈 의견·질문 글·추천 아이템·평점 후기)만 숨기고, 그 밖(댓글)이면 아무것도 하지 않는다
     */
    void autoHide(String target, Long targetId);
}
