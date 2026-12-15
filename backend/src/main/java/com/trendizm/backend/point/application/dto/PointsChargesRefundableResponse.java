package com.trendizm.backend.point.application.dto;

import java.time.LocalDateTime;

/**
 * 지금 환불할 수 있는 충전 하나(GET /api/points/charges/refundable). 충전과 그 묶음 두 엔티티로 만들어서
 * from(entity) 대신 PointChargeServiceImpl이 만든다. 그 충전에서 받은 포인트 중 쓰고 남은 만큼(refundableAmount)만 환불한다.
 * refundableUntil까지(결제 확인 후 7일) 회원이 직접 환불할 수 있다.
 * 예: { "id": 3, "orderName": "트렌디즘 포인트 5,000P", "amount": 5000, "refundableAmount": 4800, ... }
 */
public record PointsChargesRefundableResponse(
        Long id,
        String orderName,
        int amount,
        int refundableAmount,
        LocalDateTime approvedAt,
        LocalDateTime refundableUntil
) {
}
