package com.trendizm.backend.point.application.port;

import com.trendizm.backend.point.application.dto.PointChargeResponse;

/**
 * PG(포트원) 충전 유스케이스 (in 포트). 1원 = 1P.
 * 흐름: 주문 만들기(createCharge) → 화면에서 포트원 결제창 → 결제 확인(confirmCharge) 또는 웹훅(handleWebhook).
 * 포인트는 PG에 직접 조회한 결제가 PAID이고 금액이 주문과 같을 때만, 주문 하나에 한 번 지급한다.
 * 화면의 결제 결과나 웹훅 본문은 믿지 않는다.
 */
public interface PointChargeService {

    /**
     * 충전 주문을 만든다(READY). 주문 번호는 서버가 만든다.
     * 금액이 1,000~100,000원이 아니거나 1,000원 단위가 아니면 POINT_CHARGE_INVALID_AMOUNT, PG 설정이 없으면 POINT_PG_UNAVAILABLE
     */
    PointChargeResponse createCharge(Long userId, int amount);

    /**
     * 결제창이 끝난 뒤 화면이 부른다. PG에 결제를 조회해 확인되면 포인트를 지급하고 PAID 주문을 돌려준다.
     * 이미 지급한 주문이면 다시 지급하지 않고 그대로 돌려준다(웹훅이 먼저 처리한 경우 포함).
     * 내 주문이 아니거나 없으면 POINT_CHARGE_NOT_FOUND, 아직 결제 전이면 POINT_CHARGE_NOT_PAID,
     * 결제 시도 실패·취소·금액 불일치면 POINT_CHARGE_FAILED, PG에 연결하지 못하면 POINT_PG_UNAVAILABLE.
     * 결제 시도 실패는 주문을 READY로 두므로, 같은 주문으로 다시 결제에 성공하면 그때 지급한다
     */
    PointChargeResponse confirmCharge(Long userId, String orderId);

    /**
     * 포트원 웹훅. 본문은 받은 바이트 그대로, 헤더는 webhook-id·webhook-timestamp·webhook-signature 값(없으면 null)이다.
     * 서명을 확인한 뒤, 우리 주문의 결제 알림이면 PG에 다시 조회해 결제 확인과 같은 규칙으로 처리한다.
     * 화면이 결제 확인을 부르지 못하고 닫혀도 포인트가 지급되게 한다.
     * 서명이 틀리면 POINT_WEBHOOK_INVALID, PG에 연결하지 못하면 POINT_PG_UNAVAILABLE(포트원이 나중에 다시 보낸다)
     */
    void handleWebhook(byte[] body, String webhookId, String webhookTimestamp, String webhookSignature);
}
