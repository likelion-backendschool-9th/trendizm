package com.trendizm.backend.item.application.dto;

import com.trendizm.backend.item.domain.entity.Item;

/**
 * 질문 글 목록의 추천 아이템 미리보기(캐러셀 카드 하나). 목록은 보는 사람을 받지 않으므로 항상 잠긴 상태로 보여 준다.
 * 아이템 정보(이름·가격·이미지 등)는 담지 않고, 추천한 사람의 연령대·성별과 추천 수만 준다.
 */
public record ItemPreviewResponse(
        Long id,
        String targetAgeGroup,
        String targetGender,
        long likeCount
) {

    /** 추천 수는 서비스에서 묶음 조회로 채운다: from(item).withLikeCount(...) */
    public static ItemPreviewResponse from(Item item) {
        return new ItemPreviewResponse(item.getId(), item.getTargetAgeGroup(), item.getTargetGender(), 0);
    }

    public ItemPreviewResponse withLikeCount(long likeCount) {
        return new ItemPreviewResponse(id, targetAgeGroup, targetGender, likeCount);
    }
}
