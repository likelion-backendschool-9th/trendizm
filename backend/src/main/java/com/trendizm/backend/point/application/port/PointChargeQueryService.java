package com.trendizm.backend.point.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.point.application.dto.AdminPointsStatsResponse;
import com.trendizm.backend.point.application.dto.PointChargeAdminDetailResponse;
import com.trendizm.backend.point.application.dto.PointChargeAdminItemResponse;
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
     * 조건에 맞는 충전이 없으면 POINT_CHARGE_NOT_FOUND를 쓰지 않고 빈 페이지를 준다
     */
    PageResponse<PointChargeAdminItemResponse> search(String filter, String keyword, List<Long> userIds, int page, int size);

    /** 이번 달 충전 금액(결제 확인된 주문)·환불 금액(지급한 포인트의 환불만)과, 환불 중·취소 필요 건수 */
    AdminPointsStatsResponse getStats();

    /**
     * 충전 하나와 지금 환불·취소할 수 있는 금액(실제 처리 refundByAdmin과 같은 기준).
     * 지급된 충전은 min(남은 포인트, 지갑 잔액). 금액이 달라 지급하지 않은 결제는 PG에 조회해, 결제 완료이고 아직 취소되지 않았으면
     * 결제 금액, 포트원에 없거나 이미 취소됐으면 0. PG에 연결하지 못하면 예외 대신 refundableAmount를 null로 둔다.
     * 없으면 POINT_CHARGE_NOT_FOUND
     */
    PointChargeAdminDetailResponse getCharge(Long chargeId);
}
