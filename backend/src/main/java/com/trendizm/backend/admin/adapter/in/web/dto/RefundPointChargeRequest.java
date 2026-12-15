package com.trendizm.backend.admin.adapter.in.web.dto;

import com.trendizm.backend.global.validation.TextPattern;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 관리자 환불·결제 취소 사유. 예: { "reason": "중복 결제 문의" } */
public record RefundPointChargeRequest(
        @NotBlank(message = "사유를 입력해 주세요.")
        @Size(max = 200, message = "사유는 200자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "사유에 쓸 수 없는 문자가 들어 있습니다.")
        String reason
) {
}
