package com.trendizm.backend.admin.adapter.in.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 신고 누적 자동 숨김 설정 변경(#210). 예: { "enabled": true, "threshold": 10 }
 * 기준 수 범위(3~100)는 서비스에서도 다시 확인한다(ACCUSE_INVALID_AUTO_HIDE_THRESHOLD)
 */
public record ChangeAutoHideRequest(
        @NotNull(message = "켜기·끄기를 보내 주세요.")
        Boolean enabled,

        @NotNull(message = "자동 숨김 기준을 입력해 주세요.")
        @Min(value = 3, message = "자동 숨김 기준은 3에서 100 사이여야 합니다.")
        @Max(value = 100, message = "자동 숨김 기준은 3에서 100 사이여야 합니다.")
        Integer threshold
) {
}
