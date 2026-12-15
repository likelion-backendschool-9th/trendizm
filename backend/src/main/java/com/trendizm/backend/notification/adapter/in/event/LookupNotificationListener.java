package com.trendizm.backend.notification.adapter.in.event;

import com.trendizm.backend.lookup.application.event.MemeContentModeratedEvent;
import com.trendizm.backend.lookup.application.event.MemeInterpretationAddedEvent;
import com.trendizm.backend.lookup.application.event.MemeInterpretationVotedEvent;
import com.trendizm.backend.notification.application.dto.command.CreateNotificationCommand;
import com.trendizm.backend.notification.domain.enums.NotificationType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 밈 검색(lookup)에서 일어난 일을 알림으로 만든다 (11.4, #86).
 * - 투표·해석 작성·관리자 조치가 커밋된 뒤에만 받는다(@TransactionalEventListener 기본값 AFTER_COMMIT). 롤백되면 알림도 없다.
 * - 받은 이벤트는 알림 명령으로 바꿔 NotificationDispatcher(알림 전용 스레드)에 넘기고 바로 돌아간다.
 * - lookup은 알림 도메인을 모르고 이벤트만 발행한다. 그래서 lookup → notification 의존이 생기지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LookupNotificationListener {

    /** MemeContentModeratedEvent.target 값. 다른 도메인 엔티티(Meme.TABLE_NAME 등)는 참조할 수 없어 같은 값을 적어 둔다 */
    static final String MEMES = "memes";
    static final String INTERPRETATIONS = "meme_interpretations";
    static final String COMMENTS = "meme_comments";

    private final NotificationDispatcher dispatcher;

    @TransactionalEventListener
    public void onVoted(MemeInterpretationVotedEvent event) {
        dispatcher.notifyLater(CreateNotificationCommand.memeVote(event.authorId(), event.voterId(), event.memeId(),
                event.interpretationId(), event.word(), event.agreeCount()));
    }

    @TransactionalEventListener
    public void onInterpretationAdded(MemeInterpretationAddedEvent event) {
        dispatcher.notifyLater(CreateNotificationCommand.memeInterpretation(event.memeOwnerId(), event.authorId(),
                event.memeId(), event.interpretationId(), event.word()));
    }

    /** 관리자가 글을 숨기거나 지웠다. 작성자에게 사유를 알린다. 모르는 대상·조치면 로그만 남긴다 */
    @TransactionalEventListener
    public void onContentModerated(MemeContentModeratedEvent event) {
        NotificationType type = moderatedType(event.target(), event.action());
        if (type == null) {
            log.warn("알 수 없는 관리자 조치라 알림을 만들지 않음 target={} action={}", event.target(), event.action());
            return;
        }
        dispatcher.notifyLater(CreateNotificationCommand.contentModerated(type, event.authorId(), event.memeId(),
                event.targetId(), event.reasonLabel()));
    }

    static NotificationType moderatedType(String target, String action) {
        if (MEMES.equals(target) && "hidden".equals(action)) {
            return NotificationType.MEME_HIDDEN;
        }
        if (INTERPRETATIONS.equals(target) && "hidden".equals(action)) {
            return NotificationType.INTERPRETATION_HIDDEN;
        }
        if (COMMENTS.equals(target) && "deleted".equals(action)) {
            return NotificationType.COMMENT_DELETED;
        }
        return null;
    }
}
