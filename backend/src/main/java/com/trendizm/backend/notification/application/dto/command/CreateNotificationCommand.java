package com.trendizm.backend.notification.application.dto.command;

import com.trendizm.backend.notification.domain.enums.NotificationType;

/**
 * 알림 만들기. 다른 도메인 이벤트를 받는 리스너(adapter/in/event)가 이벤트를 이 명령으로 바꿔 넘긴다.
 *
 * @param receiverId 알림을 받는 회원. 관리자 전원에게 보내는 알림(NotificationService.notifyAdmins)은 null
 * @param actorId 알림을 일으킨 회원(투표한 사람, 해석을 쓴 사람). receiverId와 같으면 알림을 만들지 않는다.
 *                관리자 조치·신고 알림은 null
 * @param memeId 밈 문서. 신고 알림은 null
 * @param interpretationId 해석. 해석 알림·해석 숨김 알림이 아니면 null
 * @param targetId 관리자 조치·신고의 대상 id(문서·해석·댓글), 아이템 활동 알림은 질문 글 id. 밈 알림은 null
 * @param subject 알림 문구에 넣을 글자 (NotificationType 참고)
 * @param eventCount MEME_VOTE면 그 해석의 현재 동의 수, ACCUSE_REACHED면 신고 수, ACCUSE_AUTO_HIDDEN이면 닫은 신고 수,
 *                   ITEM_UNLOCKED면 받은 포인트, 나머지는 1
 */
public record CreateNotificationCommand(
        NotificationType type,
        Long receiverId,
        Long actorId,
        Long memeId,
        Long interpretationId,
        Long targetId,
        String subject,
        int eventCount
) {

    public static CreateNotificationCommand memeVote(Long receiverId, Long voterId, Long memeId, Long interpretationId,
                                                     String word, int agreeCount) {
        return new CreateNotificationCommand(NotificationType.MEME_VOTE, receiverId, voterId, memeId, interpretationId,
                null, word, agreeCount);
    }

    public static CreateNotificationCommand memeInterpretation(Long receiverId, Long authorId, Long memeId,
                                                               Long interpretationId, String word) {
        return new CreateNotificationCommand(NotificationType.MEME_INTERPRETATION, receiverId, authorId, memeId,
                interpretationId, null, word, 1);
    }

    /**
     * 관리자가 작성자의 글을 숨기거나 지웠다. type은 MEME_HIDDEN, INTERPRETATION_HIDDEN, COMMENT_DELETED,
     * ITEM_QUESTION_HIDDEN, ITEM_RECOMMENDATION_HIDDEN, RATING_REVIEW_HIDDEN 중 하나다.
     * 해석 숨김이면 interpretationId에도 대상 id를 넣는다. 아이템·평점은 memeId가 null이다
     */
    public static CreateNotificationCommand contentModerated(NotificationType type, Long authorId, Long memeId,
                                                             Long targetId, String reasonLabel) {
        Long interpretationId = type == NotificationType.INTERPRETATION_HIDDEN ? targetId : null;
        return new CreateNotificationCommand(type, authorId, null, memeId, interpretationId, targetId, reasonLabel, 1);
    }

    /**
     * 아이템 질문 글에서 일어난 일(추천 등록, 댓글·답글, 잠금 해제). 누르면 질문 글로 가도록 targetId에 질문 글 id를 넣는다.
     * count는 ITEM_UNLOCKED면 받은 포인트, 나머지는 1
     */
    public static CreateNotificationCommand itemActivity(NotificationType type, Long receiverId, Long actorId,
                                                         Long questionId, String questionTitle, int count) {
        return new CreateNotificationCommand(type, receiverId, actorId, null, null, questionId, questionTitle, count);
    }

    /** 관리자 전원에게 보내는 신고 알림. 받는 회원은 NotificationService.notifyAdmins가 채운다 */
    public static CreateNotificationCommand accuseReached(Long targetId, String targetLabel, long openCount) {
        return new CreateNotificationCommand(NotificationType.ACCUSE_REACHED, null, null, null, null, targetId,
                targetLabel, (int) Math.min(openCount, Integer.MAX_VALUE));
    }

    /** 관리자 전원에게 보내는 자동 숨김 알림(#215). 받는 회원은 NotificationService.notifyAdmins가 채운다 */
    public static CreateNotificationCommand accuseAutoHidden(Long targetId, String targetLabel, int closedCount) {
        return new CreateNotificationCommand(NotificationType.ACCUSE_AUTO_HIDDEN, null, null, null, null, targetId,
                targetLabel, closedCount);
    }

    /** 같은 알림을 다른 회원에게 보낼 때 쓴다 */
    public CreateNotificationCommand withReceiver(Long receiverId) {
        return new CreateNotificationCommand(type, receiverId, actorId, memeId, interpretationId, targetId, subject,
                eventCount);
    }
}
