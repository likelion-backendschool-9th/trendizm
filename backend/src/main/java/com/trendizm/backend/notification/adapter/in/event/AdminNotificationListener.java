package com.trendizm.backend.notification.adapter.in.event;

import com.trendizm.backend.admin.application.event.AdminAutoHiddenEvent;
import com.trendizm.backend.admin.application.event.AdminContentModeratedEvent;
import com.trendizm.backend.notification.application.dto.command.CreateNotificationCommand;
import com.trendizm.backend.notification.domain.enums.NotificationType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 관리자가 아이템·평점의 글을 숨기거나 댓글을 지운 것을 작성자 알림으로 만든다 (#138).
 * 밈의 관리자 조치는 LookupNotificationListener가 받는다. 아이템·평점은 사유를 아는 admin이 이벤트를 발행한다.
 * 신고 누적 자동 숨김(AdminAutoHiddenEvent)은 관리자 전원에게 알린다(#215). 작성자 알림은 숨김 처리가 따로 발행한다.
 * 커밋된 뒤에만 받고(@TransactionalEventListener 기본값 AFTER_COMMIT), 알림 전용 스레드(NotificationDispatcher)에 넘긴다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminNotificationListener {

    /** AdminContentModeratedEvent.target 값. 다른 도메인 엔티티(ItemQuestion.TABLE_NAME 등)는 참조할 수 없어 같은 값을 적어 둔다 */
    static final String ITEM_QUESTIONS = "item_questions";
    static final String ITEMS = "items";
    static final String ITEM_COMMENTS = "item_comments";
    static final String RATINGS = "ratings";

    private final NotificationDispatcher dispatcher;

    @TransactionalEventListener
    public void onContentModerated(AdminContentModeratedEvent event) {
        NotificationType type = moderatedType(event.target(), event.action());
        if (type == null) {
            log.warn("알 수 없는 관리자 조치라 알림을 만들지 않음 target={} action={}", event.target(), event.action());
            return;
        }
        dispatcher.notifyLater(CreateNotificationCommand.contentModerated(type, event.authorId(), null,
                event.targetId(), event.reasonLabel()));
    }

    /** 대상 이름은 신고 알림과 같은 것(AccuseNotificationListener.TARGET_LABELS)을 써서 화면이 같은 신고 내역 탭으로 보낸다 */
    @TransactionalEventListener
    public void onAutoHidden(AdminAutoHiddenEvent event) {
        String label = AccuseNotificationListener.TARGET_LABELS.getOrDefault(event.target(), "게시물");
        dispatcher.notifyAdminsLater(CreateNotificationCommand.accuseAutoHidden(event.targetId(), label,
                event.closedCount()));
    }

    static NotificationType moderatedType(String target, String action) {
        if ("hidden".equals(action)) {
            if (ITEM_QUESTIONS.equals(target)) {
                return NotificationType.ITEM_QUESTION_HIDDEN;
            }
            if (ITEMS.equals(target)) {
                return NotificationType.ITEM_RECOMMENDATION_HIDDEN;
            }
            if (RATINGS.equals(target)) {
                return NotificationType.RATING_REVIEW_HIDDEN;
            }
        }
        if ("deleted".equals(action) && ITEM_COMMENTS.equals(target)) {
            return NotificationType.COMMENT_DELETED;
        }
        return null;
    }
}
