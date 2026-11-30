package com.trendizm.backend.lookup.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 관리자 숨김 변경. 예: { "hidden": true, "reason": "hate" } 숨기기, { "hidden": false } 숨김 해제.
 * 숨길 때는 사유(sexual, hate, ad, false_info, etc)가 필수이고 작성자 알림에 쓴다. 숨김 해제 때는 보내지 않아도 된다.
 */
public record ChangeVisibilityRequest(
        @NotNull(message = "숨길지(hidden)를 보내 주세요.")
        Boolean hidden,

        @Size(max = 30, message = "사유는 sexual, hate, ad, false_info, etc 중 하나여야 합니다.")
        String reason
) {
}
