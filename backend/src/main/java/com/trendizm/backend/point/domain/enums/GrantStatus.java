package com.trendizm.backend.point.domain.enums;

/**
 * 충전 포인트 지급 상태. point_charges.grant_status에 이름 그대로 저장한다.
 * PG 결제 상태는 PaymentStatus가 따로 나타낸다
 */
public enum GrantStatus {
    /** 아직 포인트를 주지 않았다(결제 확인 전) */
    PENDING,
    /** 포인트를 줬다 */
    GRANTED,
    /** 포인트를 주지 않고 끝났다(결제 취소, 결제 금액이 주문과 다름) */
    NOT_GRANTED,
    /** 포인트를 줬다가 환불했다(남은 포인트만큼, 금액은 refundedAmount) */
    REFUNDED
}
