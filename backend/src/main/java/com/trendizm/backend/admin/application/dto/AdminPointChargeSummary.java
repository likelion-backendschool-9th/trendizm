package com.trendizm.backend.admin.application.dto;

import com.trendizm.backend.member.application.dto.MemberContact;
import com.trendizm.backend.point.application.dto.PointChargeAdminItem;
import java.time.LocalDateTime;

/** 관리자 충전 목록의 한 줄. 회원이 없으면 닉네임은 "알 수 없는 회원"이다 */
public record AdminPointChargeSummary(
        Long id,
        String orderId,
        String nickname,
        int amount,
        LocalDateTime approvedAt,
        String paymentStatus,
        String grantStatus,
        boolean refunding
) {

    public static AdminPointChargeSummary of(PointChargeAdminItem item, MemberContact member) {
        return new AdminPointChargeSummary(item.id(), item.orderId(),
                member == null ? "알 수 없는 회원" : member.nickname(),
                item.amount(), item.approvedAt(), item.paymentStatus(), item.grantStatus(), item.refunding());
    }
}
