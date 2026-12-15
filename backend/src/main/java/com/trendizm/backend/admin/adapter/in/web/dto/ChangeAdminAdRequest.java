package com.trendizm.backend.admin.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;

/** 관리자 추천 아이템 광고 표시·해제. 예: { "marked": true } 표시, { "marked": false } 해제 */
public record ChangeAdminAdRequest(
        @NotNull(message = "광고로 표시할지(marked)를 보내 주세요.")
        Boolean marked
) {
}
