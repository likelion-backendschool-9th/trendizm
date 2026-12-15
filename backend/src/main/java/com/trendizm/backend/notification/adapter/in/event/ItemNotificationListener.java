package com.trendizm.backend.notification.adapter.in.event;

import com.trendizm.backend.item.application.event.ItemCommentAddedEvent;
import com.trendizm.backend.item.application.event.ItemRecommendationAddedEvent;
import com.trendizm.backend.item.application.event.ItemUnlockedEvent;
import com.trendizm.backend.notification.application.dto.command.CreateNotificationCommand;
import com.trendizm.backend.notification.domain.enums.NotificationType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 트렌드 아이템(item)에서 일어난 일을 알림으로 만든다 (#138).
 * - 커밋된 뒤에만 받고(@TransactionalEventListener 기본값 AFTER_COMMIT), 알림 전용 스레드(NotificationDispatcher)에 넘긴다.
 * - 내가 내 글에 한 일과 알림을 끈 회원은 NotificationService가 거른다.
 * - item은 알림 도메인을 모르고 이벤트만 발행한다. 그래서 item → notification 의존이 생기지 않는다.
 */
@Component
@RequiredArgsConstructor
public class ItemNotificationListener {

    private final NotificationDispatcher dispatcher;

    @TransactionalEventListener
    public void onRecommendationAdded(ItemRecommendationAddedEvent event) {
        dispatcher.notifyLater(CreateNotificationCommand.itemActivity(NotificationType.ITEM_RECOMMENDATION,
                event.questionAuthorId(), event.recommenderId(), event.questionId(), event.questionTitle(), 1));
    }

    /**
     * 답글이면 부모 댓글 작성자에게 답글 알림을 보낸다. 질문 작성자에게는 새 댓글 알림을 보내되,
     * 질문 작성자가 곧 부모 댓글 작성자면 답글 알림 하나만 보낸다(같은 일로 알림 두 개가 가지 않게).
     * 받는 사람이 댓글 쓴 회원을 차단했으면 item이 그 자리를 null로 보내므로 건너뛴다.
     */
    @TransactionalEventListener
    public void onCommentAdded(ItemCommentAddedEvent event) {
        Long parentAuthor = event.parentAuthorId();
        if (parentAuthor != null) {
            dispatcher.notifyLater(CreateNotificationCommand.itemActivity(NotificationType.ITEM_REPLY, parentAuthor,
                    event.commenterId(), event.questionId(), event.questionTitle(), 1));
        }
        if (event.questionAuthorId() != null && !event.questionAuthorId().equals(parentAuthor)) {
            dispatcher.notifyLater(CreateNotificationCommand.itemActivity(NotificationType.ITEM_COMMENT,
                    event.questionAuthorId(), event.commenterId(), event.questionId(), event.questionTitle(), 1));
        }
    }

    @TransactionalEventListener
    public void onUnlocked(ItemUnlockedEvent event) {
        dispatcher.notifyLater(CreateNotificationCommand.itemActivity(NotificationType.ITEM_UNLOCKED,
                event.recommenderId(), event.unlockerId(), event.questionId(), event.questionTitle(),
                event.earnAmount()));
    }
}
