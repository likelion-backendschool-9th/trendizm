package com.trendizm.backend.point.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;

/** 충전 주문 만들기. 예: { "amount": 5000 }. 범위·단위는 서비스가 검사한다 */
public record CreatePointChargeRequest(
        @NotNull(message = "충전 금액을 입력해 주세요.")
        Integer amount
) {
}
