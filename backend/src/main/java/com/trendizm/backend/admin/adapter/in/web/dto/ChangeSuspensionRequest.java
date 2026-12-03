package com.trendizm.backend.admin.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;

/** 관리자 회원 이용 제한·해제. 예: { "suspended": true } 제한, { "suspended": false } 해제 */
public record ChangeSuspensionRequest(
        @NotNull(message = "이용을 제한할지(suspended)를 보내 주세요.")
        Boolean suspended
) {
}
