package com.trendizm.backend.admin.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;

/** 관리자 단어 경고 걸기·풀기. 예: { "warned": true } 걸기, { "warned": false } 풀기 */
public record ChangeWarningRequest(
        @NotNull(message = "경고할지(warned)를 보내 주세요.")
        Boolean warned
) {
}
