package com.trendizm.backend.point.application.dto;

import com.trendizm.backend.point.domain.entity.PointCharge;
import java.time.LocalDateTime;

/**
 * 충전 주문. 화면은 orderId를 포트원 결제창의 paymentId로, orderName을 주문 이름으로, amount를 결제 금액으로 넘긴다.
 * status는 ChargeStatus 이름(READY, PAID, FAILED)이다.
 * 예: { "id": 1, "orderId": "point-...", "orderName": "트렌디즘 포인트 5,000P", "amount": 5000, "status": "READY", ... }
 */
public record PointChargeResponse(
        Long id,
        String orderId,
        String orderName,
        int amount,
        String status,
        LocalDateTime createdAt,
        LocalDateTime approvedAt
) {

    public static PointChargeResponse from(PointCharge charge) {
        return new PointChargeResponse(charge.getId(), charge.getOrderId(), orderName(charge.getAmount()),
                charge.getAmount(), charge.getStatus().name(), charge.getCreatedAt(), charge.getApprovedAt());
    }

    private static String orderName(int amount) {
        return "트렌디즘 포인트 %,dP".formatted(amount);
    }
}
