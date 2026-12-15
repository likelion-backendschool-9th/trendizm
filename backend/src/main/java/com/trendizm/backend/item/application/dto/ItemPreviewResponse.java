package com.trendizm.backend.item.application.dto;

import com.trendizm.backend.item.application.port.out.external.ItemPreviewRow;
import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import java.util.List;

/**
 * 질문 글 목록의 추천 아이템 미리보기(캐러셀 카드 하나). 목록은 보는 사람을 받지 않으므로 항상 잠긴 상태로 보여 준다.
 * 아이템 정보(이름·가격·이미지 등)는 담지 않고, 추천한 사람의 연령대·성별, 광고 표시 slug 목록(ItemAdDisclosure, 관리자가 표시했으면 admin-marked 포함), 추천 수만 준다.
 */
public record ItemPreviewResponse(
        Long id,
        String targetAgeGroup,
        String targetGender,
        List<String> adDisclosures,
        long likeCount
) {

    /** 추천 수 없이(0) 만든다. 목록은 추천 수까지 한 번에 고른 from(ItemPreviewRow)를 쓴다 */
    public static ItemPreviewResponse from(Item item) {
        return new ItemPreviewResponse(item.getId(), item.getTargetAgeGroup(), item.getTargetGender(),
                slugs(item.getAdDisclosures()), 0);
    }

    /** 목록 미리보기 조회 결과(필요한 칼럼과 추천 수만 담긴 줄)로 만든다. 광고 표시는 빈 목록이라 서비스가 withAdDisclosures로 채운다 */
    public static ItemPreviewResponse from(ItemPreviewRow row) {
        return new ItemPreviewResponse(row.getId(), row.getTargetAgeGroup(), row.getTargetGender(),
                List.of(),
                row.getLikeCount() == null ? 0 : row.getLikeCount());
    }

    /** null이면 광고 표시 칸이 생기기 전에 등록한 아이템이라 해당 없음으로 본다 */
    public ItemPreviewResponse withAdDisclosures(List<ItemAdDisclosure> adDisclosures) {
        return new ItemPreviewResponse(id, targetAgeGroup, targetGender,
                slugs(adDisclosures == null ? List.of(ItemAdDisclosure.NONE) : adDisclosures), likeCount);
    }

    private static List<String> slugs(List<ItemAdDisclosure> adDisclosures) {
        return adDisclosures.stream().map(ItemAdDisclosure::getSlug).toList();
    }
}
