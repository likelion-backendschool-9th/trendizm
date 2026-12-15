package com.trendizm.backend.chat.adapter.in.event;

import com.trendizm.backend.chat.application.port.ChatService;
import com.trendizm.backend.member.application.event.MemberAnonymizedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 탈퇴 30일이 지나 익명화된 회원의 챗봇 대화를 지운다. 본인만 보는 글인데, 익명화되면 본인도 로그인할 수 없어 지울 방법이 없다.
 * 익명화와 같은 트랜잭션에서 지운다(@EventListener). 실패하면 익명화도 취소되고 다음 실행에서 함께 다시 시도된다.
 */
@Component
@RequiredArgsConstructor
public class MemberAnonymizedListener {

    private final ChatService chatService;

    @EventListener
    public void onAnonymized(MemberAnonymizedEvent event) {
        chatService.deleteAllConversations(event.memberId());
    }
}
