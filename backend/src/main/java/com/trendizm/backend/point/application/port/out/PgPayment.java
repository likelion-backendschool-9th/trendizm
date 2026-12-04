package com.trendizm.backend.point.application.port.out;

import java.util.Set;

/**
 * PG(포트원)에 조회한 결제 (PaymentGateway.findPayment). 금액은 원 단위다.
 * status는 포트원 결제 상태 그대로다. 예: READY, PAID, FAILED, CANCELLED, PARTIAL_CANCELLED
 */
public record PgPayment(String paymentId, String status, long totalAmount, String currency) {

    /** 지급하지 않고 실패로 끝낼 상태 */
    private static final Set<String> FAILED_STATUSES = Set.of("FAILED", "CANCELLED", "PARTIAL_CANCELLED");

    public boolean isPaid() {
        return "PAID".equals(status);
    }

    public boolean isFailed() {
        return FAILED_STATUSES.contains(status);
    }

    /** 원화 결제인지. 응답에 통화가 없으면 원화로 본다(우리 채널은 원화만 쓴다) */
    public boolean isKrw() {
        return currency == null || currency.isBlank() || "KRW".equals(currency) || "CURRENCY_KRW".equals(currency);
    }
}
