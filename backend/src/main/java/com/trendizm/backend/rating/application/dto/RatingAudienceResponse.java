package com.trendizm.backend.rating.application.dto;

import java.util.List;

/**
 * 콘텐츠를 좋아한(싫어한) 사람들의 공통 특성 TOP5 (평점 상세 "주로 이런 사람들이 좋아했어요").
 * - participants: 그쪽에 공개 후기를 남긴 회원 수(탈퇴 회원 제외)
 * - minParticipants: 특성을 보여 주는 최소 회원 수. 이보다 적으면 enough = false이고 모든 value가 null이다
 *   (참여자가 적으면 특성으로 회원이 짐작될 수 있어서)
 * - traits: 항목(연령대·성별·MBTI·직업·취미)마다 가장 많은 회원이 고른 값. 항상 다섯 줄이고, 같은 값을 고른 회원이
 *   minShared명보다 적으면(공통이라고 보기 어려움) value는 null이다. 회원 수는 주지 않는다
 */
public record RatingAudienceResponse(int participants, int minParticipants, boolean enough, List<Trait> traits) {

    /** 항목 하나. value는 선택지 이름 그대로(예: "20대 초반")이고, 보여 줄 값이 없으면 null */
    public record Trait(String code, String label, String value) {
    }
}
