package com.trendizm.backend.item.adapter.in.event;

import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.member.application.event.MemberAnonymizedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 탈퇴 30일이 지나 익명화된 회원의 추천 아이템에서, 등록할 때 복사해 둔 연령대·성별을 비우고 그 회원의 차단 목록을 지운다.
 * member는 익명화할 때 사용자화 정보를 개인정보로 보고 지우는데, 복사본이 남으면 익명화 뒤에도 그 회원의 추천 카드에 보인다.
 * 익명화와 같은 트랜잭션에서 비운다(@EventListener, chat의 MemberAnonymizedListener와 같은 방식).
 * 실패하면 익명화도 취소되고 다음 실행에서 함께 다시 시도된다. 이름은 다른 도메인의 리스너와 빈 이름이 겹치지 않게 둔다
 */
@Component
@RequiredArgsConstructor
public class MemberRecommenderProfileListener {

    private final ItemService itemService;

    @EventListener
    public void onAnonymized(MemberAnonymizedEvent event) {
        itemService.clearRecommenderProfile(event.memberId());
        // 그 회원이 한 차단 목록도 지운다(다른 회원을 누가 차단했는지는 개인 기록이다)
        itemService.clearBlocks(event.memberId());
    }
}
