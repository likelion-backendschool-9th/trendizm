package com.trendizm.backend.item.application.dto.command;

import com.trendizm.backend.item.application.dto.ItemQuestionConditionsResponse;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;

/** 질문 글 작성. 대분류는 소분류에서 정해진다. conditions는 질문자가 찾는 조건(선택)이다 */
public record CreateItemQuestionCommand(Long userId, ItemSubcategory subcategory, String title, String content,
                                        ItemQuestionConditionsResponse conditions) {

    /** 찾는 조건 없이 쓴다 */
    public CreateItemQuestionCommand(Long userId, ItemSubcategory subcategory, String title, String content) {
        this(userId, subcategory, title, content, ItemQuestionConditionsResponse.EMPTY);
    }
}
