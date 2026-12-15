package com.trendizm.backend.admin.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 관리자 평점 콘텐츠 숨김 변경. 예: { "hidden": true } 숨기기, { "hidden": false } 숨김 해제.
 * 콘텐츠는 관리자가 등록해 알릴 작성자가 없으므로 사유를 받지 않는다
 */
public record ChangeContentVisibilityRequest(
        @NotNull(message = "숨길지(hidden)를 보내 주세요.")
        Boolean hidden
) {
}
