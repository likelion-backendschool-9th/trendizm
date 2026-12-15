package com.trendizm.backend.item.application.dto;

import com.trendizm.backend.item.domain.entity.ItemQuestion;

/**
 * 질문자가 찾는 조건(와이어프레임 상세의 "질문자가 찾는 조건"). 모두 선택이고, 적지 않은 칸은 null이다.
 * 예: { "style": "세련된", "color": "화이트", "feel": "따뜻한", "material": "폭신폭신한" }
 */
public record ItemQuestionConditions(String style, String color, String feel, String material) {

    public static final ItemQuestionConditions EMPTY = new ItemQuestionConditions(null, null, null, null);

    public static ItemQuestionConditions from(ItemQuestion question) {
        return new ItemQuestionConditions(question.getWantedStyle(), question.getWantedColor(),
                question.getWantedFeel(), question.getWantedMaterial());
    }
}
