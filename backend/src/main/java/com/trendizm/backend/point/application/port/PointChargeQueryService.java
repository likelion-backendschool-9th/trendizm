package com.trendizm.backend.point.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.point.application.dto.PointChargeAdminDetail;
import com.trendizm.backend.point.application.dto.PointChargeAdminItem;
import com.trendizm.backend.point.application.dto.PointChargeAdminStats;
import java.util.List;

/**
 * 관리자 충전 조회 (in 포트). 관리자 API(admin)만 부른다. 호출은 admin → point 한쪽이다.
 * 목록에서 결제 대기(READY)는 빠지고, granted·refunding·refunded·not_granted는 서로 겹치지 않는다.
 */
public interface PointChargeQueryService {

    /**
     * 충전 목록(최신순). filter는 all, granted, refunding, refunded, not_granted.
     * 그 밖이면 POINT_CHARGE_FILTER_INVALID.
     * keyword가 있으면 주문번호 일부 또는 userIds에 든 회원의 충전이다. keyword가 없으면 userIds는 쓰지 않는다.
     * 없으면 POINT_CHARGE_NOT_FOUND는 목록에는 쓰지 않고 빈 페이지를 준다
     */
    PageResponse<PointChargeAdminItem> search(String filter, String keyword, List<Long> userIds, int page, int size);

    /** 이번 달 충전·환불 금액과, 환불 중·취소 필요 건수 */
    PointChargeAdminStats getStats();

    /**
     * 충전 하나와 지금 환불·취소할 수 있는 금액.
     * 금액이 달라 지급하지 않은 결제는 PG에 실제 결제 금액을 조회한다. PG에 연결하지 못하면 POINT_PG_UNAVAILABLE.
     * 없으면 POINT_CHARGE_NOT_FOUND
     */
    PointChargeAdminDetail getCharge(Long chargeId);
}
