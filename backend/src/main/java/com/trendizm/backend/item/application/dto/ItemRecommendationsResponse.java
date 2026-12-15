package com.trendizm.backend.item.application.dto;

import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 추천 아이템 하나.
 * 잠겨 있으면(locked = true) 아이템 정보(title, seller, price, tags, description, imageUrl, linkUrl)는 null이다.
 * 추천한 사람 정보(닉네임·연령대·성별)와 열람 가격은 잠겨 있어도 보여 준다.
 * mine은 보는 사람이 등록자인지다. 등록자에게는 처음부터 열린 상태로 보여 준다.
 * likeCount는 "추천해요" 수, likedByMe는 보는 사람이 눌렀는지다(잠겨 있어도 보여 준다). 서비스에서 withLikes로 채운다.
 * adDisclosures는 광고 표시 slug 목록(ItemAdDisclosure, 관리자가 표시했으면 admin-marked 포함)이다. 포인트를 쓰기 전에 알 수 있게 잠겨 있어도 보여 준다.
 * accusedByMe는 보는 사람이 이 아이템을 이미 신고했는지다(처리된 신고 포함). 서비스에서 withAccusedByMe로 채운다.
 */
public record ItemRecommendationsResponse(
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
    public static ItemRecommendationsResponse from(Item item) {
        return new ItemRecommendationsResponse(item.getId(), item.getQuestionId(), null, false, false,
                item.getTitle(), item.getSeller(), item.getPrice(),
                item.getTags() == null ? List.of() : List.copyOf(item.getTags()),
                item.getDescription(), item.getImageUrl(), item.getLinkUrl(),
                item.getTargetAgeGroup(), item.getTargetGender(),
                item.getAdDisclosures().stream().map(ItemAdDisclosure::getSlug).toList(),
                item.getUnlockPrice(), 0, false, false, item.getCreatedAt());
    }

    /** 잠긴 정보를 지운 사본 */
    public ItemRecommendationsResponse lock() {
        return new ItemRecommendationsResponse(id, questionId, authorNickname, mine, true,
                null, null, null, null, null, null, null,
                targetAgeGroup, targetGender, adDisclosures, unlockPrice, likeCount, likedByMe, accusedByMe, createdAt);
    }

    public ItemRecommendationsResponse withAuthor(String authorNickname) {
        return new ItemRecommendationsResponse(id, questionId, authorNickname, mine, locked, title, seller, price, tags,
                description, imageUrl, linkUrl, targetAgeGroup, targetGender, adDisclosures, unlockPrice, likeCount,
                likedByMe, accusedByMe, createdAt);
    }

    public ItemRecommendationsResponse withMine(boolean mine) {
        return new ItemRecommendationsResponse(id, questionId, authorNickname, mine, locked, title, seller, price, tags,
                description, imageUrl, linkUrl, targetAgeGroup, targetGender, adDisclosures, unlockPrice, likeCount,
                likedByMe, accusedByMe, createdAt);
    }

    public ItemRecommendationsResponse withLikes(long likeCount, boolean likedByMe) {
        return new ItemRecommendationsResponse(id, questionId, authorNickname, mine, locked, title, seller, price, tags,
                description, imageUrl, linkUrl, targetAgeGroup, targetGender, adDisclosures, unlockPrice, likeCount,
                likedByMe, accusedByMe, createdAt);
    }

    public ItemRecommendationsResponse withAccusedByMe(boolean accusedByMe) {
        return new ItemRecommendationsResponse(id, questionId, authorNickname, mine, locked, title, seller, price, tags,
                description, imageUrl, linkUrl, targetAgeGroup, targetGender, adDisclosures, unlockPrice, likeCount,
                likedByMe, accusedByMe, createdAt);
    }
}
