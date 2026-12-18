package com.trendizm.backend.notification.application.dto;

import com.trendizm.backend.notification.domain.entity.Notification;
import com.trendizm.backend.notification.domain.enums.NotificationType;
import java.time.LocalDateTime;

/**
 * 알림 목록 한 줄. 화면 주소(link)는 담지 않는다. 밈 화면 주소가 바뀌어도 알림이 깨지지 않게,
 * 화면이 type·memeId·interpretationId로 주소를 만든다.
 *
 * @param type "meme-vote"(내 해석에 동의), "meme-interpretation"(내 문서에 새 해석),
 *             "meme-hidden"·"interpretation-hidden"·"comment-deleted"(관리자가 내 글을 숨김·삭제),
 *             "item-question-hidden"·"item-recommendation-hidden"·"rating-review-hidden"(관리자가 아이템·평점 글을 숨김),
 *             "item-recommendation"(내 질문에 추천 아이템), "item-comment"(내 질문 또는 내가 등록한 추천 아이템에 댓글), "item-reply"(내 댓글에 답글),
 *             "item-unlocked"(내 추천이 열려 포인트를 받음),
 *             "accuse-reached"(관리자에게: 신고가 기준 수만큼 쌓임),
 *             "accuse-auto-hidden"(관리자에게: 신고 누적으로 글이 자동으로 숨겨짐)
 * @param memeId 신고 알림은 null
 * @param interpretationId 해석 관련 알림이 아니면 null
 * @param targetId 관리자 조치·신고의 대상 id(문서·해석·댓글), 아이템 활동 알림은 질문 글 id. 밈 알림은 null
 * @param subject 밈 알림은 밈 단어, 관리자 조치 알림은 사유 이름, 신고 알림은 대상 이름, 아이템 활동 알림은 질문 제목
 * @param count meme-vote면 그 해석의 동의 수, accuse-reached면 신고 수, accuse-auto-hidden이면 닫은 신고 수, item-unlocked면 받은 포인트, 나머지는 1
 * @param occurredAt 알림이 생기거나 묶인 마지막 시각. 목록은 이 값의 최신순이다
 */
public record NotificationsResponse(
        Long id,
        String type,
        Long memeId,
        Long interpretationId,
        Long targetId,
        String subject,
        int count,
        String message,
        boolean read,
        LocalDateTime occurredAt
) {

    public static NotificationsResponse from(Notification notification) {
        return new NotificationsResponse(
                notification.getId(),
                notification.getType().slug(),
                notification.getMemeId(),
                notification.getInterpretationId(),
                notification.getTargetId(),
                notification.getSubject(),
                notification.getEventCount(),
                message(notification),
                notification.isRead(),
                notification.getLastEventAt());
    }

    /** 문구는 저장하지 않고 조회할 때 만든다. 동의 수가 바뀌면 문구도 따라 바뀐다 */
    // 회원에게 보이는 문구는 화면과 같이 "의견"이라고 부른다(#320). 신고 대상 이름 "밈 해석"(ACCUSE_*)은 저장된 값이라 그대로 둔다
    private static String message(Notification notification) {
        // enum switch는 익명 클래스(NotificationsResponse$1)를 만들어 'DTO는 record' 규칙(ArchitectureTest)에 걸려서 if로 쓴다
        String subject = notification.getSubject();
        NotificationType type = notification.getType();
        if (type == NotificationType.MEME_VOTE) {
            return "‘%s’에 쓴 의견에 동의 %d개가 달렸어요.".formatted(subject, notification.getEventCount());
        }
        if (type == NotificationType.MEME_HIDDEN) {
            return "등록한 밈 문서가 ‘%s’ 사유로 숨김 처리됐어요.".formatted(subject);
        }
        if (type == NotificationType.INTERPRETATION_HIDDEN) {
            return "작성한 의견이 ‘%s’ 사유로 숨김 처리됐어요.".formatted(subject);
        }
        if (type == NotificationType.COMMENT_DELETED) {
            return "작성한 댓글이 ‘%s’ 사유로 삭제됐어요.".formatted(subject);
        }
        if (type == NotificationType.ITEM_RECOMMENDATION) {
            return "‘%s’ 질문에 새 추천 아이템이 등록됐어요.".formatted(subject);
        }
        if (type == NotificationType.ITEM_COMMENT) {
            return "‘%s’ 질문에 새 댓글이 달렸어요.".formatted(subject);
        }
        if (type == NotificationType.ITEM_REPLY) {
            return "‘%s’ 질문에 쓴 댓글에 답글이 달렸어요.".formatted(subject);
        }
        if (type == NotificationType.ITEM_UNLOCKED) {
            return "‘%s’ 질문에 추천한 아이템을 누군가 열어 %dP를 받았어요.".formatted(subject, notification.getEventCount());
        }
        if (type == NotificationType.ITEM_QUESTION_HIDDEN) {
            return "작성한 질문 글이 ‘%s’ 사유로 숨김 처리됐어요.".formatted(subject);
        }
        if (type == NotificationType.ITEM_RECOMMENDATION_HIDDEN) {
            return "추천한 아이템이 ‘%s’ 사유로 숨김 처리됐어요.".formatted(subject);
        }
        if (type == NotificationType.RATING_REVIEW_HIDDEN) {
            return "작성한 평점 후기가 ‘%s’ 사유로 숨김 처리됐어요.".formatted(subject);
        }
        if (type == NotificationType.ACCUSE_REACHED) {
            return "%s 신고가 %d건 쌓였어요. 확인해 주세요.".formatted(subject, notification.getEventCount());
        }
        if (type == NotificationType.ACCUSE_AUTO_HIDDEN) {
            return "%s 신고가 %d건 쌓여 자동으로 숨겼어요. 확인해 주세요.".formatted(subject, notification.getEventCount());
        }
        return "‘%s’에 새 의견이 달렸어요.".formatted(subject);
    }
}
