package com.trendizm.backend.point.application.dto;

/**
 * 관리자 포인트 현황.
 * monthlyChargeAmount·monthlyRefundAmount는 이번 달(서버 시간대, 결제 확인 시각·환불 완료 시각 기준)이다.
 * 충전 금액은 그 달에 결제 확인된 주문 금액의 합(총액)이라, 나중에 환불·취소된 결제도 들어간다. 환불 금액은 결제 취소(금액 불일치)도 포함한다.
 * refundingCount는 환불 중 건수, cancelRequiredCount는 지급하지 않았고 결제 취소가 필요한(PAID / NOT_GRANTED, 취소 진행 중 제외) 건수다.
 * 건수 둘은 목록 필터 refunding·not_granted(취소 필요)와 같은 기준이고, 이번 달로 자르지 않는다.
 */
public record PointChargeAdminStats(
        long monthlyChargeAmount,
        long monthlyRefundAmount,
        long refundingCount,
        long cancelRequiredCount
) {
}
