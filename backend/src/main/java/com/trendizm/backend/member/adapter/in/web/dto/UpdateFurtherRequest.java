package com.trendizm.backend.member.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * PUT /api/members/me/further. 고른 선택지 id 전체를 보낸다(보내지 않은 답은 지워진다). 아무것도 고르지 않았으면 빈 목록.
 * 선택지는 모두 합쳐 100개 남짓이라 200개를 넘으면 잘못된 요청으로 본다
 */
public record UpdateFurtherRequest(
        @NotNull(message = "고른 답 목록을 보내 주세요.")
        @Size(max = 200, message = "고른 답이 너무 많습니다.")
        List<@NotNull(message = "고른 답에 빈 값이 있습니다.") Long> optionIds
) {
}
