package com.trendizm.backend.point.application.port;

import com.trendizm.backend.point.application.dto.PointsChargeRefundResponse;
import com.trendizm.backend.point.application.dto.PointsChargesConfirmResponse;
import com.trendizm.backend.point.application.dto.PointsChargesRefundableResponse;
import com.trendizm.backend.point.application.dto.PointsChargesResponse;
import java.util.List;

/**
 * PG(포트원) 충전 유스케이스 (in 포트). 1원 = 1P.
 * 흐름: 주문 만들기(createCharge) → 화면에서 포트원 결제창 → 결제 확인(confirmCharge) 또는 웹훅(handleWebhook).
 * 포인트는 PG에 직접 조회한 결제가 PAID이고 금액이 주문과 같을 때만, 주문 하나에 한 번 지급한다.
 * 화면의 결제 결과나 웹훅 본문은 믿지 않는다.
 * 환불: 그 충전에서 받은 포인트 중 쓰고 남은 만큼만 일부 환불한다(무료 포인트를 먼저 쓴 것으로 계산, 무료 포인트는 환불하지 않음).
 */
public interface PointChargeService {

    /**
     * 충전 주문을 만든다(READY). 주문 번호는 서버가 만든다.
     * 금액이 1,000~100,000원이 아니거나 1,000원 단위가 아니면 POINT_CHARGE_INVALID_AMOUNT, PG 설정이 없으면 POINT_PG_UNAVAILABLE
     */
    PointsChargesResponse createCharge(Long userId, int amount);

    /**
     * 결제창이 끝난 뒤 화면이 부른다. PG에 결제를 조회해 확인되면 포인트를 지급하고 PAID 주문을 돌려준다.
     * 이미 지급한 주문이면 다시 지급하지 않고 그대로 돌려준다(웹훅이 먼저 처리한 경우 포함).
     * 내 주문이 아니거나 없으면 POINT_CHARGE_NOT_FOUND, 아직 결제 전이면 POINT_CHARGE_NOT_PAID,
     * 결제 시도 실패·취소·금액 불일치면 POINT_CHARGE_FAILED, PG에 연결하지 못하면 POINT_PG_UNAVAILABLE.
     * 결제 시도 실패는 주문을 READY로 두므로, 같은 주문으로 다시 결제에 성공하면 그때 지급한다
     */
    PointsChargesConfirmResponse confirmCharge(Long userId, String orderId);

    /**
     * 포트원 웹훅. 본문은 받은 바이트 그대로, 헤더는 webhook-id·webhook-timestamp·webhook-signature 값(없으면 null)이다.
     * 서명을 확인한 뒤, 우리 주문의 결제 알림이면 PG에 다시 조회해 결제 확인과 같은 규칙으로 처리한다.
     * 화면이 결제 확인을 부르지 못하고 닫혀도 포인트가 지급되게 한다.
     * 서명이 틀리면 POINT_WEBHOOK_INVALID, PG에 연결하지 못하면 POINT_PG_UNAVAILABLE(포트원이 나중에 다시 보낸다)
     */
    void handleWebhook(byte[] body, String webhookId, String webhookTimestamp, String webhookSignature);

    /** 회원이 지금 직접 환불할 수 있는 충전(결제 확인 후 7일 안, 남은 포인트가 있음). 최근 것부터 */
    List<PointsChargesRefundableResponse> getRefundableCharges(Long userId);

    /**
     * 회원이 자기 충전을 환불한다. 그 충전에서 남은 포인트만큼 PG 결제를 일부 취소하고 포인트를 뺀다(REFUND).
     * 내 충전이 아니거나 없으면 POINT_CHARGE_NOT_FOUND, 결제하지 않았거나 이미 환불했으면 POINT_REFUND_NOT_ALLOWED,
     * 결제 확인 후 7일이 지났으면 POINT_REFUND_PERIOD_EXPIRED, 남은 포인트가 없으면 POINT_REFUND_NOTHING,
     * PG가 거절하면 POINT_REFUND_REJECTED(포인트를 되돌리고 REFUND_CANCEL 내역), PG에 연결하지 못하면 POINT_PG_UNAVAILABLE
     * (취소됐는지 알 수 없어 포인트는 뺀 채로 환불 중으로 두고, 마무리 스케줄러가 PG에 다시 조회해 정한다).
     * PG가 취소를 접수만 했으면(REQUESTED) 환불 중인 주문(grantStatus GRANTED, refundedAmount 있음, refundedAt 없음)을 돌려주고 스케줄러가 마무리한다
     */
    PointsChargeRefundResponse refund(Long userId, Long chargeId);

    /**
     * 관리자 환불. 관리자 API(admin)가 부른다. 처리한 관리자(adminId)와 사유(reason)를 충전에 남긴다.
     * - 포인트를 지급한 충전: 회원 환불과 같지만 기간(7일)을 보지 않는다
     * - 결제 금액이 주문과 달라 지급하지 않은 결제(paymentStatus PAID, grantStatus NOT_GRANTED): PG 결제 금액 전체를 취소한다.
     *   포인트는 주지 않았으므로 빼지 않고 내역도 남기지 않는다. 포트원 콘솔에서 이미 전액 취소했으면 PG를 부르지 않고 닫기만 한다
     * - 그 밖(결제 전, 취소된 결제, 이미 환불했거나 환불 중): POINT_REFUND_NOT_ALLOWED
     * 사유가 비었거나 200자를 넘거나 제어 문자가 있으면 POINT_REFUND_REASON_INVALID. PG 오류는 회원 환불과 같다
     */
    PointsChargesResponse refundByAdmin(Long chargeId, Long adminId, String reason);

    /**
     * 환불 중인 충전 하나를 PG에 다시 조회해 정한다(관리자 확인용). PG의 취소 금액이 환불 금액과 같으면 마무리(REFUNDED),
     * 취소된 것이 없으면 포인트를 되돌리고(REFUND_CANCEL), 그 밖이면(금액이 다름, 아직 처리 중, 조회 실패) 환불 중으로 둔다.
     * 금액 불일치 결제의 관리자 취소도 같지만 포인트가 없어서, 마무리하면 CANCELLED / NOT_GRANTED, 되돌리면 취소 전 상태로만 돌아간다.
     * 환불 중이 아니면 그대로 돌려준다. 없으면 POINT_CHARGE_NOT_FOUND
     */
    PointsChargesResponse resolvePendingRefund(Long chargeId);

    /** 환불을 시작한 지 1분이 지났는데 아직 환불 중인 충전을 모두 resolvePendingRefund와 같이 정하고, 마무리·되돌린 수를 돌려준다 */
    int resolvePendingRefunds();
}
