package com.trendizm.backend.item.application.event;

/**
 * 다른 회원이 추천 아이템을 처음 열어 추천한 회원이 포인트를 받았다. 커밋된 뒤 받는다.
 * 이미 연 회원이 다시 열거나 자기 추천을 열 때는 포인트가 움직이지 않으므로 발행하지 않는다.
 * - earnAmount: 추천한 회원이 받은 포인트
 */
public record ItemUnlockedEvent(
        Long questionId,
        String questionTitle,
        Long itemId,
        Long recommenderId,
        Long unlockerId,
        int earnAmount
) {
}
