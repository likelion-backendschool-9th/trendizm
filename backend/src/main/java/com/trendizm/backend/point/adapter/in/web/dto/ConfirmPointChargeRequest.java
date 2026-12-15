package com.trendizm.backend.point.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** 결제 확인. orderId는 주문 만들기 응답의 값(포트원 paymentId)이다. 예: { "orderId": "point-..." } */
public record ConfirmPointChargeRequest(
        @NotBlank(message = "주문 번호를 입력해 주세요.")
        @Pattern(regexp = "^[A-Za-z0-9-]{1,64}$", message = "주문 번호가 올바르지 않습니다.")
        String orderId
) {
}
