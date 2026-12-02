package com.trendizm.backend.item.application.dto;

import com.trendizm.backend.item.application.port.out.ItemPreviewRow;
import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;

/**
 * 질문 글 목록의 추천 아이템 미리보기(캐러셀 카드 하나). 목록은 보는 사람을 받지 않으므로 항상 잠긴 상태로 보여 준다.
 * 아이템 정보(이름·가격·이미지 등)는 담지 않고, 추천한 사람의 연령대·성별, 광고 표시 slug(ad, self-paid, none), 추천 수만 준다.
 */
public record ItemPreviewResponse(
        Long id,
        String targetAgeGroup,
        String targetGender,
        String adDisclosure,
        long likeCount
) {

    /** 추천 수 없이(0) 만든다. 목록은 추천 수까지 한 번에 고른 from(ItemPreviewRow)를 쓴다 */
    public static ItemPreviewResponse from(Item item) {
        return new ItemPreviewResponse(item.getId(), item.getTargetAgeGroup(), item.getTargetGender(),
                item.getAdDisclosure().getSlug(), 0);
    }

    /** 목록 미리보기 조회 결과(필요한 칼럼과 추천 수만 담긴 줄)로 만든다 */
    public static ItemPreviewResponse from(ItemPreviewRow row) {
        return new ItemPreviewResponse(row.getId(), row.getTargetAgeGroup(), row.getTargetGender(),
                ItemAdDisclosure.valueOf(row.getAdDisclosure()).getSlug(),
                row.getLikeCount() == null ? 0 : row.getLikeCount());
    }
}
