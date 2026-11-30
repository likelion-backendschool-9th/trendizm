package com.trendizm.backend.lookup.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;

/** 관리자 숨김 변경. 예: { "hidden": true } 숨기기, { "hidden": false } 숨김 해제 */
public record ChangeVisibilityRequest(
        @NotNull(message = "숨길지(hidden)를 보내 주세요.")
        Boolean hidden
) {
}
