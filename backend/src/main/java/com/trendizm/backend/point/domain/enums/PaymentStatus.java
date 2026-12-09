package com.trendizm.backend.point.domain.enums;

/**
 * PG(포트원) 결제 상태. point_charges.payment_status에 이름 그대로 저장한다.
 * 포인트를 줬는지는 GrantStatus가 따로 나타낸다. 예: 결제 금액이 주문과 달라 지급하지 않은 결제는 PAID / NOT_GRANTED
 */
public enum PaymentStatus {
    /** 주문만 만들었고 아직 결제가 확인되지 않았다 */
    READY,
    /** 결제됐다 */
    PAID,
    /** 결제 전체가 취소됐다(결제창에서 취소, 전액 환불, 금액 불일치 결제를 관리자가 취소) */
    CANCELLED,
    /** 결제 일부가 취소됐다(쓰고 남은 포인트만큼 환불) */
    PARTIAL_CANCELLED
}
