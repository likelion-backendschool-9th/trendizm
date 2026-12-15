package com.trendizm.backend.point.application.port.out.external;

import java.util.Optional;

/** PG(포트원) 연동. 구현체는 adapter/out/pg/PortOnePaymentGateway */
public interface PaymentGateway {

    /** API 시크릿이 설정돼 있는지. 없으면 충전 주문을 만들지 않는다 */
    boolean isConfigured();

    /**
     * 결제 정보(금액, 원화)를 PG에 미리 등록한다. 등록한 금액과 다른 결제는 PG 결제창이 막는다.
     * PG에 연결하지 못했거나 거절됐거나 설정이 없으면 BusinessException(POINT_PG_UNAVAILABLE).
     */
    void preRegister(String paymentId, long totalAmount);

    /**
     * 결제를 조회한다. PG에 없거나, 우리 상점의 결제가 아니거나,
     * 실연동 채널만 받도록 설정했는데 실연동이 아닌 채널(테스트 채널)의 결제면 비어 있다.
     * PG에 연결하지 못했거나 설정이 없으면 BusinessException(POINT_PG_UNAVAILABLE).
     */
    Optional<PgPayment> findPayment(String paymentId);

    /**
     * 결제를 amount만큼 취소한다(일부 환불). cancellableAmount는 지금 취소할 수 있다고 알고 있는 금액이고, PG의 값과 다르면 취소하지 않는다.
     * 취소가 끝났으면 true, PG가 접수만 하고 아직 처리 중이면(REQUESTED) false.
     * 취소되지 않은 것이 확실하면(잘못된 요청, PG사 오류, 취소 실패) BusinessException(POINT_REFUND_REJECTED).
     * 이미 취소된 결제이거나 취소 가능 금액이 다르면(누가 먼저 취소함) BusinessException(POINT_REFUND_ALREADY_CANCELLED).
     *   이때는 findPayment로 실제 취소 금액을 조회해 정한다.
     * PG에 연결하지 못했거나 응답을 알 수 없으면 BusinessException(POINT_PG_UNAVAILABLE). 이때는 취소됐는지 알 수 없다.
     * byAdmin이면 관리자가, 아니면 회원이 요청한 취소로 기록한다.
     */
    boolean cancelPayment(String paymentId, int amount, int cancellableAmount, String reason, boolean byAdmin);

    /**
     * 웹훅 서명과 시각을 확인하고, 결제(Transaction.*) 알림이면 paymentId를 돌려준다. 다른 종류의 알림이면 비어 있다.
     * 서명이 틀리거나, 시각이 너무 오래됐거나, 웹훅 시크릿이 설정돼 있지 않으면 BusinessException(POINT_WEBHOOK_INVALID).
     * 본문의 금액·상태는 믿지 않으므로 돌려주지 않는다. 호출한 쪽이 findPayment로 다시 조회한다.
     */
    Optional<String> readWebhook(PgWebhook webhook);
}
