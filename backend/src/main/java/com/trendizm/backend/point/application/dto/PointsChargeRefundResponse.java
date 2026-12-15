package com.trendizm.backend.point.application.dto;

import java.time.LocalDateTime;

/**
 * POST /api/points/charges/{chargeId}/refund 응답. 충전 주문(POST /api/points/charges)과 같은 값이다.
 * 서비스가 PointsChargesResponse로 만든 뒤 of로 옮긴다.
 * 충전 주문. 화면은 orderId를 포트원 결제창의 paymentId로, orderName을 주문 이름으로, amount를 결제 금액으로 넘긴다.
 * status는 옛 상태 ChargeStatus 이름(READY, PAID, FAILED, REFUNDED)이다. 화면이 쓰고 있어서 그대로 둔다.
 * paymentStatus는 PG 결제 상태(PaymentStatus), grantStatus는 포인트 지급 상태(GrantStatus) 이름이다.
 * refundedAmount는 환불한(하는) 금액이고 0이면 환불하지 않았다.
 * 예: { "id": 1, "orderId": "point-...", "orderName": "트렌디즘 포인트 5,000P", "amount": 5000, "status": "READY", ... }
 */
public record PointsChargeRefundResponse(
        Long id,
        String orderId,
        String orderName,
        int amount,
        String status,
        String paymentStatus,
        String grantStatus,
        LocalDateTime createdAt,
        LocalDateTime approvedAt,
        int refundedAmount,
        LocalDateTime refundedAt
) {

    public static PointsChargeRefundResponse of(PointsChargesResponse value) {
        return new PointsChargeRefundResponse(value.id(), value.orderId(), value.orderName(), value.amount(),
                value.status(), value.paymentStatus(), value.grantStatus(), value.createdAt(), value.approvedAt(),
                value.refundedAmount(), value.refundedAt());
    }
}
