package com.trendizm.backend.item.application.dto;

import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.entity.ItemQuestion;
import com.trendizm.backend.item.domain.entity.ItemUnlock;
import java.time.LocalDateTime;

/**
 * 마이페이지 "열어본 아이템"의 한 줄. 내가 100P로 연 추천 아이템이다(이미 연 아이템이라 잠기지 않은 정보를 준다).
 * unlockId는 열람 기록 번호, unlockedAt은 연 시각, paidPoints는 연 당시 낸 포인트다.
 * available이 false면 아이템이나 질문 글이 숨겨졌거나 없어진 것이라, 아이템·질문 정보는 모두 null이다.
 * 서비스에서 채운다: from(unlock).withItem(item, question)
 */
public record ItemsUnlockedMeResponse(
        Long unlockId,
        LocalDateTime unlockedAt,
        int paidPoints,
        boolean available,
        Long itemId,
        String title,
        String seller,
        Integer price,
        String imageUrl,
        String linkUrl,
        Long questionId,
        String questionTitle
) {

    public static ItemsUnlockedMeResponse from(ItemUnlock unlock) {
        return new ItemsUnlockedMeResponse(unlock.getId(), unlock.getCreatedAt(), unlock.getPrice(), false,
                null, null, null, null, null, null, null, null);
    }

    /** 아이템과 질문 글이 모두 공개일 때만 내용을 채운다. 하나라도 숨겨졌거나 없으면 그대로(볼 수 없음) 둔다 */
    public ItemsUnlockedMeResponse withItem(Item item, ItemQuestion question) {
        if (item == null || question == null || !item.isPublic() || !question.isPublic()) {
            return this;
        }
        return new ItemsUnlockedMeResponse(unlockId, unlockedAt, paidPoints, true, item.getId(), item.getTitle(),
                item.getSeller(), item.getPrice(), item.getImageUrl(), item.getLinkUrl(), question.getId(),
                question.getTitle());
    }
}
