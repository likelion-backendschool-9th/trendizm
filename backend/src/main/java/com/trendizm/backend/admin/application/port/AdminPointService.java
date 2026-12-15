package com.trendizm.backend.admin.application.port;

import com.trendizm.backend.admin.application.dto.AdminPointsChargeRefundResponse;
import com.trendizm.backend.admin.application.dto.AdminPointsChargeResolveResponse;
import com.trendizm.backend.admin.application.dto.AdminPointsChargeResponse;
import com.trendizm.backend.admin.application.dto.AdminPointsChargesResponse;
import com.trendizm.backend.point.application.dto.AdminPointsStatsResponse;

/** 관리자 포인트 관리. 조회·환불은 point in 포트만 부르고, 회원 닉네임·이메일은 member in 포트로 채운다 */
public interface AdminPointService {

    /**
     * 충전 목록(20건 기본, 최신순). filter는 all·granted·refunding·refunded·not_granted. 그 밖이면 point가 POINT_CHARGE_FILTER_INVALID를 던진다.
     * q는 주문번호 일부 또는 회원 닉네임·이메일. 앞뒤의 보이지 않는 글자는 지운다. 비었으면 거르지 않는다.
     * 회원은 최근 가입한 100명까지만 찾고, 100명 이상 걸리면 memberSearchTruncated가 true다
     */
    AdminPointsChargesResponse getCharges(String filter, String keyword, int page, int size);

    /** 이번 달 충전·환불 금액, 환불 중 건수, 취소가 필요한 지급 안 됨 건수 */
    AdminPointsStatsResponse getStats();

    /** 충전 하나. 없으면 point가 POINT_CHARGE_NOT_FOUND를 던진다 */
    AdminPointsChargeResponse getCharge(Long chargeId);

    /**
     * 지급된 충전은 환불, 금액이 달라 지급하지 않은 결제(PAID / NOT_GRANTED)는 PG 전액 취소.
     * 사유·처리자는 point의 refundByAdmin이 남긴다. 끝나면 상세를 다시 읽어 돌려준다
     */
    AdminPointsChargeRefundResponse refund(Long chargeId, Long adminId, String reason);

    /** 환불 중인 충전을 포트원에 다시 확인한다. 끝나면 상세를 다시 읽어 돌려준다 */
    AdminPointsChargeResolveResponse resolve(Long chargeId);
}
