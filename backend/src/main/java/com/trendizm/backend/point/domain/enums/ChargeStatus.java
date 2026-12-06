package com.trendizm.backend.point.domain.enums;

/**
 * PG 충전 주문 상태. point_charges.status에 이름 그대로 저장한다.
 * 주문 생성(READY) → 결제창 → 결제 확인 또는 웹훅에서 PG에 조회해 PAID(포인트 지급) 또는 FAILED로 바뀐다.
 * PAID인 충전을 환불하면 REFUNDED가 된다(그 충전에서 쓰고 남은 만큼만 일부 환불, 금액은 refundedAmount).
 */
public enum ChargeStatus {
    /** 주문만 만들었고 아직 결제가 확인되지 않았다 */
    READY,
    /** PG 결제를 확인하고 포인트를 지급했다 */
    PAID,
    /** 결제가 취소됐거나, 결제 금액이 주문과 달라 지급하지 않았다. 결제 시도 실패(카드 거절 등)는 READY로 남는다 */
    FAILED,
    /** 남은 포인트를 환불했다. 환불한 금액은 refundedAmount */
    REFUNDED
}
