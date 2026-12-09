package com.trendizm.backend.point.application.dto;

import com.trendizm.backend.point.domain.entity.PointCharge;
import com.trendizm.backend.point.domain.entity.PointLot;
import java.time.LocalDateTime;

/**
 * 지금 환불할 수 있는 충전 하나(응답 DTO). 충전과 그 묶음 두 엔티티로 만들어서 of(charge, lot)를 쓴다. 그 충전에서 받은 포인트 중 쓰고 남은 만큼(refundableAmount)만 환불한다.
 * refundableUntil까지(결제 확인 후 7일) 회원이 직접 환불할 수 있다.
 * 예: { "id": 3, "orderName": "트렌디즘 포인트 5,000P", "amount": 5000, "refundableAmount": 4800, ... }
 */
public record RefundableCharge(
        Long id,
        String orderName,
        int amount,
        int refundableAmount,
        LocalDateTime approvedAt,
        LocalDateTime refundableUntil
) {

    /** lot은 그 충전으로 받은 묶음이고, 남은 양이 환불 금액이다 */
    public static RefundableCharge of(PointCharge charge, PointLot lot) {
        return new RefundableCharge(charge.getId(), PointChargeResponse.orderName(charge.getAmount()),
                charge.getAmount(), lot.getRemaining(), charge.getApprovedAt(),
                charge.getApprovedAt().plus(PointCharge.REFUND_PERIOD));
    }
}
