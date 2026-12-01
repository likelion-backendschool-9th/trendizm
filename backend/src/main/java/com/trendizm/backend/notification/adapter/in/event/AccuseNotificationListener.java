package com.trendizm.backend.notification.adapter.in.event;

import com.trendizm.backend.accuse.application.dto.AccuseThresholdReachedEvent;
import com.trendizm.backend.notification.application.dto.CreateNotificationCommand;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 신고(accuse)에서 일어난 일을 관리자 알림으로 만든다 (#86).
 * 한 대상의 처리 대기 신고가 기준 수에 처음 닿으면(AccuseThresholdReachedEvent) 관리자 전원에게 알린다.
 * 신고가 커밋된 뒤에만 받고, 저장은 NotificationDispatcher(알림 전용 스레드)에 맡긴다.
 */
@Component
@RequiredArgsConstructor
public class AccuseNotificationListener {

    /**
     * 신고 대상(테이블 이름 상수) → 알림 문구에 쓸 이름. 다른 도메인 엔티티(Meme.TABLE_NAME 등)는 참조할 수 없어 같은 값을 적어 둔다.
     * 새 신고 대상이 생기면 여기에 추가한다. 없으면 "게시물"로 보인다.
     */
    static final Map<String, String> TARGET_LABELS = Map.of(
            LookupNotificationListener.MEMES, "밈 문서",
            LookupNotificationListener.INTERPRETATIONS, "해석",
            LookupNotificationListener.COMMENTS, "댓글");

    private final NotificationDispatcher dispatcher;

    @TransactionalEventListener
    public void onThresholdReached(AccuseThresholdReachedEvent event) {
        String label = TARGET_LABELS.getOrDefault(event.target(), "게시물");
        dispatcher.notifyAdminsLater(CreateNotificationCommand.accuseReached(event.targetId(), label, event.openCount()));
    }
}
