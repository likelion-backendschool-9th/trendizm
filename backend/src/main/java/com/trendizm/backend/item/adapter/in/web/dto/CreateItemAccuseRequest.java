package com.trendizm.backend.item.adapter.in.web.dto;

import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.item.application.dto.command.CreateItemAccuseCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 질문 글·추천 아이템·댓글 신고(요청 형식은 셋 다 같다). 예: { "reason": "false_info", "description": "판매처 가격이 다릅니다." }
 * reason은 "sexual"(선정적), "hate"(혐오·비하), "ad"(광고), "false_info"(허위 정보), "etc"(기타). 기타면 description 필수.
 */
public record CreateItemAccuseRequest(
        @NotBlank(message = "신고 사유를 골라 주세요.")
        String reason,

        @Pattern(regexp = TextPattern.NO_CONTROL, message = "신고 내용에 쓸 수 없는 문자가 들어 있습니다.")
        @Size(max = 500, message = "신고 내용은 500자 이하여야 합니다.")
        String description
) {

    /** 보이지 않는 글자(공백, 폭 없는 문자 등)만 있는 내용은 쓰지 않은 것으로 보고 null로 넘긴다 */
    public CreateItemAccuseCommand toCommand(Long targetId, Long userId) {
        String written = description == null || !description.matches(TextPattern.HAS_VISIBLE)
                ? null
                : description.strip();
        return new CreateItemAccuseCommand(targetId, userId, reason, written);
    }
}
