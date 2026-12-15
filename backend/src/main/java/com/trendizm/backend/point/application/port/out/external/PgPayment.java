package com.trendizm.backend.point.application.port.out.external;

import java.util.Set;

/**
 * PG(포트원)에 조회한 결제 (PaymentGateway.findPayment). 금액은 원 단위다.
 * status는 포트원 결제 상태 그대로다. 예: READY, PAID, FAILED, CANCELLED, PARTIAL_CANCELLED
 * cancelledAmount는 지금까지 취소된 금액의 합(amount.cancelled), cancelPending은 접수만 되고 끝나지 않은 취소(REQUESTED)가 있는지다.
 * 환불 중인 충전을 마무리할지 되돌릴지 이 값으로 정한다.
 */
public record PgPayment(String paymentId, String status, long totalAmount, String currency, long cancelledAmount,
                        boolean cancelPending) {

    /** 취소 정보가 필요 없는 결제 확인용 */
    public PgPayment(String paymentId, String status, long totalAmount, String currency) {
        this(paymentId, status, totalAmount, currency, 0, false);
    }

    /** 결제가 취소된 상태. 같은 paymentId로 다시 결제할 수 없어 주문을 실패로 끝낸다 */
    private static final Set<String> CANCELLED_STATUSES = Set.of("CANCELLED", "PARTIAL_CANCELLED");

    public boolean isPaid() {
        return "PAID".equals(status);
    }

    /**
     * 결제 시도가 실패한 상태(카드 거절 등). 포트원은 같은 paymentId로 다시 시도할 수 있어서
     * 주문을 끝내지 않는다(READY로 두고, 다시 결제에 성공하면 지급한다)
     */
    public boolean isAttemptFailed() {
        return "FAILED".equals(status);
    }

    public boolean isCancelled() {
        return CANCELLED_STATUSES.contains(status);
    }

    /** 원화 결제인지. 응답에 통화가 없으면 원화로 본다(우리 채널은 원화만 쓴다) */
    public boolean isKrw() {
        return currency == null || currency.isBlank() || "KRW".equals(currency) || "CURRENCY_KRW".equals(currency);
    }
}
