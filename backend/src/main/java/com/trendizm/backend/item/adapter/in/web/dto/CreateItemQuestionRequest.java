package com.trendizm.backend.item.adapter.in.web.dto;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.item.application.dto.ItemQuestionConditionsResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 질문 글 작성. subcategory는 소분류 slug다.
 * 예: { "subcategory": "clothing", "title": "양말 추천해주세요", "content": "...",
 *       "wantedStyle": "세련된", "wantedColor": "화이트", "wantedFeel": "따뜻한", "wantedMaterial": "폭신폭신한" }
 * wanted*는 질문자가 찾는 조건(선택, 각 30자)이다. 비우거나 빼면 저장하지 않는다.
 * 제목·내용은 제어 문자(NULL 문자 등, 줄바꿈·탭 제외)를 받지 않는다(TextPattern.NO_CONTROL).
 */
public record CreateItemQuestionRequest(
        @NotBlank(message = "소분류를 선택해 주세요.")
        String subcategory,

        @NotBlank(message = "제목을 입력해 주세요.")
        @Size(max = 100, message = "제목은 100자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "제목에 쓸 수 없는 문자가 들어 있습니다.")
        String title,

        @NotBlank(message = "내용을 입력해 주세요.")
        @Size(max = 5000, message = "내용은 5000자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "내용에 쓸 수 없는 문자가 들어 있습니다.")
        String content,

        @Size(max = 30, message = "스타일은 30자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "스타일에 쓸 수 없는 문자가 들어 있습니다.")
        String wantedStyle,

        @Size(max = 30, message = "색상은 30자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "색상에 쓸 수 없는 문자가 들어 있습니다.")
        String wantedColor,

        @Size(max = 30, message = "느낌은 30자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "느낌에 쓸 수 없는 문자가 들어 있습니다.")
        String wantedFeel,

        @Size(max = 30, message = "재질은 30자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "재질에 쓸 수 없는 문자가 들어 있습니다.")
        String wantedMaterial
) {

    /** 없는 소분류 slug면 ITEM_INVALID_CATEGORY */
    public CreateItemQuestionCommand toCommand(Long userId) {
        ItemSubcategory parsed = ItemSubcategory.fromSlug(subcategory.strip())
                .orElseThrow(() -> new BusinessException(ItemErrorCode.ITEM_INVALID_CATEGORY));
        return new CreateItemQuestionCommand(userId, parsed, title.strip(), content.strip(),
                new ItemQuestionConditionsResponse(wantedStyle, wantedColor, wantedFeel, wantedMaterial));
    }
}
