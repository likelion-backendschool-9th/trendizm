package com.trendizm.backend.point.application.dto;

import com.trendizm.backend.point.domain.entity.PointCharge;
import java.time.LocalDateTime;

/**
 * 관리자 충전 목록의 한 줄. 닉네임·이메일은 회원 도메인이 채운다.
 * refunding은 환불·결제 취소를 시작했고 아직 마치지 않은 상태다.
 */
public record PointChargeAdminItemResponse(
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
        Long refundedBy
) {

    public static PointChargeAdminItemResponse from(PointCharge charge) {
        return new PointChargeAdminItemResponse(charge.getId(), charge.getUserId(), charge.getOrderId(), charge.getAmount(),
                charge.getPaymentStatus().name(), charge.getGrantStatus().name(), charge.isRefundPending(),
                charge.getApprovedAt(), charge.getRefundedAmount(), charge.getRefundedAt(),
                charge.getRefundReason(), charge.getRefundedBy());
    }
}
