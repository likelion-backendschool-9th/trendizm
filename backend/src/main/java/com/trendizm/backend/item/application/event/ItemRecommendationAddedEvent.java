package com.trendizm.backend.item.application.event;

/**
 * 질문 글에 추천 아이템이 달렸다. 질문 작성자에게 알림을 보낼 때 쓴다. 커밋된 뒤 받는다(@TransactionalEventListener).
 * 추천 아이템 이름·내용은 포인트를 내야 보이는 값이라 담지 않는다. 알림에는 질문 제목만 쓴다.
 */
public record ItemRecommendationAddedEvent(
        Long questionId,
        String questionTitle,
        Long questionAuthorId,
        Long itemId,
        Long recommenderId
) {
}
