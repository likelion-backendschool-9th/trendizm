package com.trendizm.backend.admin.application.dto;

/**
 * 특성 TOP5의 한 줄. 항목(attribute, 예: ageGroup)에서 가장 많은 회원이 고른 값(value, 예: "20대 초반")과 그 회원 수.
 * 그 항목에 답한 회원이 없으면 value는 null, count는 0이다
 */
public record AdminRatingTraitResponse(String attribute, String label, String value, long count) {
}
