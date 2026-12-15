package com.trendizm.backend.rating.application.dto;

import java.util.List;

/** 콘텐츠 하나에 공개 후기를 남긴 회원 id. 좋아요·싫어요로 나눈다 (관리자 특성 집계) */
public record RatingParticipantsResponse(List<Long> likeUserIds, List<Long> dislikeUserIds) {
}
