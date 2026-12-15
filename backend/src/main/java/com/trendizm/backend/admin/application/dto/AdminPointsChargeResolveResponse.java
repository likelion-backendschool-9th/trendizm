package com.trendizm.backend.admin.application.dto;

import com.trendizm.backend.member.application.dto.MemberContactResponse;
import com.trendizm.backend.point.application.dto.PointChargeAdminDetailResponse;
import java.time.LocalDateTime;

/**
 * POST /api/admin/points/charges/{chargeId}/resolve 응답. 충전 상세(GET /api/admin/points/charges/{chargeId})와 같은 값이다.
 * 관리자가 고른 충전. 처리한 관리자가 없으면 refundedByNickname은 null
 */
public record AdminPointsChargeResolveResponse(
        Long id,
        String orderId,
        String nickname,
        String email,
        int amount,
        String paymentStatus,
        String grantStatus,
        boolean refunding,
        LocalDateTime approvedAt,
        int refundedAmount,
        LocalDateTime refundedAt,
        String refundReason,
        Long refundedBy,
        String refundedByNickname,
        /** PG에 연결하지 못해 알 수 없으면 null */
        Integer refundableAmount
) {

    public static AdminPointsChargeResolveResponse of(PointChargeAdminDetailResponse charge,
            MemberContactResponse member, MemberContactResponse admin) {
        return new AdminPointsChargeResolveResponse(charge.id(), charge.orderId(),
                member == null ? "알 수 없는 회원" : member.nickname(),
                member == null ? "" : member.email(),
                charge.amount(), charge.paymentStatus(), charge.grantStatus(), charge.refunding(),
                charge.approvedAt(), charge.refundedAmount(), charge.refundedAt(), charge.refundReason(),
                charge.refundedBy(), admin == null ? null : admin.nickname(), charge.refundableAmount());
    }
}
