package com.trendizm.backend.admin.application.dto;

import java.util.List;

/**
 * 콘텐츠 하나의 좋아요·싫어요한 회원 특성 TOP5. 공개 후기를 남긴 회원 기준이다.
 * like·dislike는 항목 순서(연령대, 성별, MBTI, 직업, 취미)대로 항목마다 한 줄이다
 */
public record AdminRatingTraits(
        Long contentId,
        long likeCount,
        long dislikeCount,
        List<AdminRatingTrait> like,
        List<AdminRatingTrait> dislike
) {
}
