package com.trendizm.backend.point.application.dto;

import com.trendizm.backend.point.domain.entity.PointCharge;
import java.time.LocalDateTime;

/**
 * 충전 주문. 화면은 orderId를 포트원 결제창의 paymentId로, orderName을 주문 이름으로, amount를 결제 금액으로 넘긴다.
 * status는 옛 상태 ChargeStatus 이름(READY, PAID, FAILED, REFUNDED)이다. 화면이 쓰고 있어서 그대로 둔다.
 * paymentStatus는 PG 결제 상태(PaymentStatus), grantStatus는 포인트 지급 상태(GrantStatus) 이름이다. refundedAmount는 환불한(하는) 금액이고 0이면 환불하지 않았다.
 * 예: { "id": 1, "orderId": "point-...", "orderName": "트렌디즘 포인트 5,000P", "amount": 5000, "status": "READY", ... }
 */
public record PointsChargesResponse(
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

    public static PointsChargesResponse from(PointCharge charge) {
        return new PointsChargesResponse(charge.getId(), charge.getOrderId(), orderName(charge.getAmount()),
                charge.getAmount(), charge.getStatus().name(), charge.getPaymentStatus().name(),
                charge.getGrantStatus().name(), charge.getCreatedAt(), charge.getApprovedAt(),
                charge.getRefundedAmount(), charge.getRefundedAt());
    }

    /** 결제창 주문 이름. 환불 목록에서도 같은 이름을 쓴다 */
    public static String orderName(int amount) {
        return "트렌디즘 포인트 %,dP".formatted(amount);
    }
}
