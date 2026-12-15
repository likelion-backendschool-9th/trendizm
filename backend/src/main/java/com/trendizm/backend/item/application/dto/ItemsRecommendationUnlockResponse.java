package com.trendizm.backend.item.application.dto;

import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 추천 아이템 열람(POST /api/items/recommendations/{recommendationId}/unlock) 응답. 추천 아이템 목록 한 줄과 칸이 같다.
 * 내 아이템이거나 방금 열람해서 늘 열린 상태(locked = false)이고, 공감·신고 정보(likeCount·likedByMe·accusedByMe)는
 * 채우지 않는다(0, false). mine은 보는 사람이 등록자인지다.
 * adDisclosures는 광고 표시 slug 목록(ItemAdDisclosure, 관리자가 표시했으면 admin-marked 포함)이다.
 */
public record ItemsRecommendationUnlockResponse(
        Long id,
        Long questionId,
        String authorNickname,
        boolean mine,
        boolean locked,
        String title,
        String seller,
        Integer price,
        List<String> tags,
        String description,
        String imageUrl,
        String linkUrl,
        String targetAgeGroup,
        String targetGender,
        List<String> adDisclosures,
        int unlockPrice,
        long likeCount,
        boolean likedByMe,
        boolean accusedByMe,
        LocalDateTime createdAt
) {

    /** 열린 상태(모든 정보 포함) */
    public static ItemsRecommendationUnlockResponse from(Item item) {
        return new ItemsRecommendationUnlockResponse(item.getId(), item.getQuestionId(), null, false, false,
                item.getTitle(), item.getSeller(), item.getPrice(),
                item.getTags() == null ? List.of() : List.copyOf(item.getTags()),
                item.getDescription(), item.getImageUrl(), item.getLinkUrl(),
                item.getTargetAgeGroup(), item.getTargetGender(),
                item.getAdDisclosures().stream().map(ItemAdDisclosure::getSlug).toList(),
                item.getUnlockPrice(), 0, false, false, item.getCreatedAt());
    }

    public ItemsRecommendationUnlockResponse withAuthor(String authorNickname) {
        return new ItemsRecommendationUnlockResponse(id, questionId, authorNickname, mine, locked, title, seller, price,
                tags, description, imageUrl, linkUrl, targetAgeGroup, targetGender, adDisclosures, unlockPrice,
                likeCount, likedByMe, accusedByMe, createdAt);
    }

    public ItemsRecommendationUnlockResponse withMine(boolean mine) {
        return new ItemsRecommendationUnlockResponse(id, questionId, authorNickname, mine, locked, title, seller, price,
                tags, description, imageUrl, linkUrl, targetAgeGroup, targetGender, adDisclosures, unlockPrice,
                likeCount, likedByMe, accusedByMe, createdAt);
    }
}
