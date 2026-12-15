package com.trendizm.backend.admin.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;

/** 피드 숨김. 예: { "hidden": true }면 숨기고, false면 숨김을 푼다 */
public record ChangeFeedVisibilityRequest(
        @NotNull(message = "숨김 여부를 정해 주세요.") Boolean hidden
) {
}
