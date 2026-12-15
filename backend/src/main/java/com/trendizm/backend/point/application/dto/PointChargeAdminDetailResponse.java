package com.trendizm.backend.point.application.dto;

import java.time.LocalDateTime;

/**
 * 관리자 충전 상세. refundableAmount는 지금 환불·취소할 수 있는 금액이다.
 * 지급된 충전은 그 충전에서 남은 포인트, 금액이 달라 지급하지 않은 결제(PAID / NOT_GRANTED)는 PG가 받은 실제 결제 금액이다.
 * 그 밖(이미 환불, 이미 취소, 결제 대기)은 0이다. PG에 물어봐야 하는데 PG에 연결하지 못했으면 null이다(상세는 그대로 준다).
 */
public record PointChargeAdminDetailResponse(
        Long id,
        Long userId,
        String orderId,
        int amount,
        String paymentStatus,
        String grantStatus,
        boolean refunding,
        LocalDateTime approvedAt,
        int refundedAmount,
        LocalDateTime refundedAt,
        String refundReason,
        Long refundedBy,
        Integer refundableAmount
) {

    public static PointChargeAdminDetailResponse of(PointChargeAdminItemResponse item, Integer refundableAmount) {
        return new PointChargeAdminDetailResponse(item.id(), item.userId(), item.orderId(), item.amount(),
                item.paymentStatus(), item.grantStatus(), item.refunding(), item.approvedAt(),
                item.refundedAmount(), item.refundedAt(), item.refundReason(), item.refundedBy(),
                refundableAmount);
    }
}
