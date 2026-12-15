package com.trendizm.backend.feed.adapter.in.event;

import com.trendizm.backend.feed.application.port.FeedClickService;
import com.trendizm.backend.member.application.event.MemberAnonymizedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 탈퇴 30일이 지나 익명화된 회원의 피드 기록(클릭 기록, 회원 클러스터)을 지운다. 회원마다 남는 관심 기록이라 익명화되면 남길 이유가 없다.
 * 익명화와 같은 트랜잭션에서 지운다(@EventListener, chat의 MemberAnonymizedListener와 같은 방식).
 * 실패하면 익명화도 취소되고 다음 실행에서 함께 다시 시도된다. 이름은 다른 도메인의 리스너와 빈 이름이 겹치지 않게 둔다
 */
@Component
@RequiredArgsConstructor
public class MemberFeedCleanupListener {

    private final FeedClickService feedClickService;

    @EventListener
    public void onAnonymized(MemberAnonymizedEvent event) {
        feedClickService.deleteRecordsOf(event.memberId());
    }
}
