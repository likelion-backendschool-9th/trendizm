package com.trendizm.backend.save.adapter.in.event;

import com.trendizm.backend.member.application.event.MemberAnonymizedEvent;
import com.trendizm.backend.save.application.port.SaveService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 탈퇴 30일이 지나 익명화된 회원의 저장 기록을 지운다(#229). 본인만 보는 목록이라 익명화되면 남길 이유가 없다.
 * 익명화와 같은 트랜잭션에서 지운다(@EventListener, chat·activity의 리스너와 같은 방식).
 * 실패하면 익명화도 취소되고 다음 실행에서 함께 다시 시도된다.
 * 이름은 다른 도메인의 리스너와 빈 이름이 겹치지 않게 다르게 둔다
 */
@Component
@RequiredArgsConstructor
public class MemberSaveCleanupListener {

    private final SaveService saveService;

    @EventListener
    public void onAnonymized(MemberAnonymizedEvent event) {
        saveService.deleteAllOf(event.memberId());
    }
}
