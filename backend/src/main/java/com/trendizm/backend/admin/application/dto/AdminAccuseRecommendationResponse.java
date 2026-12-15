package com.trendizm.backend.admin.application.dto;

import java.util.List;

/**
 * 신고된 추천 아이템의 판매처·링크·이미지와 광고 표시. 관리자가 포인트로 열지 않고 광고인지 판단할 때 본다.
 * seller, linkUrl, imageUrl은 등록할 때 비웠으면 null.
 * adDisclosures는 광고 표시 slug 목록(예: ["free-product"])이고, 관리자가 광고로 표시했으면 admin-marked가 들어 있다.
 */
public record AdminAccuseRecommendationResponse(
        String seller,
        String linkUrl,
        String imageUrl,
        List<String> adDisclosures
) {
}
