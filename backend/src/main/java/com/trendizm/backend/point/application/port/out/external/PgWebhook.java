package com.trendizm.backend.point.application.port.out.external;

/**
 * 포트원이 보낸 웹훅 요청 그대로 (PaymentGateway.readWebhook). 서명은 원문 바이트로 확인하므로 body를 바꾸지 않는다.
 * 헤더는 Standard Webhooks 규격의 webhook-id, webhook-timestamp, webhook-signature다. 없으면 null.
 */
public record PgWebhook(byte[] body, String id, String timestamp, String signature) {
}
