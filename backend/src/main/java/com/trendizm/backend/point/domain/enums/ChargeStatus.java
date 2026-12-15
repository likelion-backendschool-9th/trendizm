package com.trendizm.backend.point.domain.enums;

/**
 * 옛 충전 주문 상태(point_charges.status). 결제 상태(PaymentStatus)와 지급 상태(GrantStatus)로 나눈 뒤에도
 * 칼럼이 NOT NULL이고 화면(PointsChargesResponse.status)이 이 값을 써서, PointCharge가 두 상태로부터 계산해 계속 채운다.
 * 상태를 판단할 때는 이 값 대신 두 상태를 쓴다. 값을 늘리지 않는다(운영 DB CHECK 제약).
 * 대응: PENDING → READY, GRANTED → PAID, NOT_GRANTED → FAILED(취소·금액 불일치), REFUNDED → REFUNDED
 */
public enum ChargeStatus {
    /** 주문만 만들었고 아직 결제가 확인되지 않았다 */
    READY,
    /** PG 결제를 확인하고 포인트를 지급했다 */
    PAID,
    /** 포인트를 주지 않고 끝났다(결제 취소, 결제 금액이 주문과 다름). 결제 시도 실패(카드 거절 등)는 READY로 남는다 */
    FAILED,
    /** 남은 포인트를 환불했다. 환불한 금액은 refundedAmount */
    REFUNDED
}
