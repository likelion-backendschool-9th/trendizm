package com.trendizm.backend.point.adapter.out.pg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.point.application.exception.PointErrorCode;
import com.trendizm.backend.point.application.port.out.PgPayment;
import com.trendizm.backend.point.application.port.out.PgWebhook;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

@DisplayName("포트원 연동 (결제 조회, 웹훅 서명)")
class PortOnePaymentGatewayTest {

    private static final String BASE_URL = "https://api.portone.test";
    private static final String API_SECRET = "test-api-secret";
    private static final String STORE_ID = "store-test";
    /** 테스트용 키(32바이트)와 그 Standard Webhooks 형식 시크릿 */
    private static final byte[] KEY = "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8);
    private static final String WEBHOOK_SECRET = "whsec_" + Base64.getEncoder().encodeToString(KEY);
    private static final Instant NOW = Instant.parse("2026-12-04T03:00:00Z");

    private MockRestServiceServer server;
    private PortOnePaymentGateway gateway;

    @BeforeEach
    void setUp() {
        gateway = gateway(API_SECRET, WEBHOOK_SECRET);
    }

    private PortOnePaymentGateway gateway(String apiSecret, String webhookSecret) {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        return new PortOnePaymentGateway(builder, apiSecret, STORE_ID, webhookSecret, BASE_URL,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("결제 조회: API 시크릿을 PortOne 헤더로 보내고 상태·금액·통화를 읽는다")
    void 결제_조회() {
        server.expect(requestTo(BASE_URL + "/payments/point-1"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "PortOne " + API_SECRET))
                .andRespond(withSuccess("""
                        {"status":"PAID","id":"point-1","storeId":"store-test","amount":{"total":5000,"taxFree":0},"currency":"KRW"}
                        """, MediaType.APPLICATION_JSON));

        assertThat(gateway.findPayment("point-1")).contains(new PgPayment("point-1", "PAID", 5000, "KRW"));
        server.verify();
    }

    @Test
    @DisplayName("결제 조회: 404면 비어 있고, 다른 상점의 결제도 비어 있다")
    void 없는_결제와_다른_상점() {
        server.expect(requestTo(BASE_URL + "/payments/none")).andRespond(withResourceNotFound());
        assertThat(gateway.findPayment("none")).isEmpty();

        PortOnePaymentGateway other = gateway(API_SECRET, WEBHOOK_SECRET);
        server.expect(requestTo(BASE_URL + "/payments/point-2")).andRespond(withSuccess("""
                {"status":"PAID","storeId":"store-other","amount":{"total":5000},"currency":"KRW"}
                """, MediaType.APPLICATION_JSON));
        assertThat(other.findPayment("point-2")).isEmpty();
    }

    @Test
    @DisplayName("결제 조회: 포트원 오류이거나 API 시크릿이 없으면 POINT_PG_UNAVAILABLE")
    void 조회_실패() {
        server.expect(requestTo(BASE_URL + "/payments/point-1")).andRespond(withServerError());
        assertThatThrownBy(() -> gateway.findPayment("point-1"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(PointErrorCode.POINT_PG_UNAVAILABLE);

        PortOnePaymentGateway unconfigured = gateway("", WEBHOOK_SECRET);
        assertThat(unconfigured.isConfigured()).isFalse();
        assertThatThrownBy(() -> unconfigured.findPayment("point-1"))
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(PointErrorCode.POINT_PG_UNAVAILABLE);
    }

    @Test
    @DisplayName("웹훅: 서명이 맞으면 결제 알림의 paymentId를 준다. 시크릿 교체 중이라 서명이 여러 개여도 하나만 맞으면 된다")
    void 웹훅_서명_확인() {
        byte[] body = paidBody("point-1");
        long timestamp = NOW.getEpochSecond();

        assertThat(gateway.readWebhook(new PgWebhook(body, "msg-1", String.valueOf(timestamp),
                "v1," + sign("msg-1", timestamp, body)))).contains("point-1");
        assertThat(gateway.readWebhook(new PgWebhook(body, "msg-1", String.valueOf(timestamp),
                "v1,d3Jvbmc= v1," + sign("msg-1", timestamp, body)))).contains("point-1");
    }

    @Test
    @DisplayName("웹훅: 본문을 바꾸거나, 다른 키로 서명했거나, 헤더가 없으면 POINT_WEBHOOK_INVALID")
    void 웹훅_서명_불일치() {
        byte[] body = paidBody("point-1");
        long timestamp = NOW.getEpochSecond();
        String signature = "v1," + sign("msg-1", timestamp, body);

        assertInvalid(new PgWebhook(paidBody("point-2"), "msg-1", String.valueOf(timestamp), signature));
        assertInvalid(new PgWebhook(body, "msg-2", String.valueOf(timestamp), signature));
        assertInvalid(new PgWebhook(body, "msg-1", String.valueOf(timestamp), "v1,d3Jvbmc="));
        assertInvalid(new PgWebhook(body, "msg-1", String.valueOf(timestamp), sign("msg-1", timestamp, body)));
        assertInvalid(new PgWebhook(body, null, String.valueOf(timestamp), signature));
        assertInvalid(new PgWebhook(body, "msg-1", "abc", signature));
    }

    @Test
    @DisplayName("웹훅: 서명이 맞아도 시각이 5분 넘게 차이 나면 거절한다(가로챈 요청 다시 보내기 방지)")
    void 오래된_웹훅() {
        byte[] body = paidBody("point-1");
        long old = NOW.minusSeconds(301).getEpochSecond();
        long future = NOW.plusSeconds(301).getEpochSecond();
        long edge = NOW.minusSeconds(300).getEpochSecond();

        assertInvalid(new PgWebhook(body, "msg-1", String.valueOf(old), "v1," + sign("msg-1", old, body)));
        assertInvalid(new PgWebhook(body, "msg-1", String.valueOf(future), "v1," + sign("msg-1", future, body)));
        assertThat(gateway.readWebhook(new PgWebhook(body, "msg-1", String.valueOf(edge), "v1," + sign("msg-1", edge, body))))
                .contains("point-1");
    }

    @Test
    @DisplayName("웹훅: 웹훅 시크릿이 설정돼 있지 않으면 모두 거절한다")
    void 시크릿_없음() {
        PortOnePaymentGateway unconfigured = gateway(API_SECRET, "");
        byte[] body = paidBody("point-1");
        long timestamp = NOW.getEpochSecond();

        assertThatThrownBy(() -> unconfigured.readWebhook(
                new PgWebhook(body, "msg-1", String.valueOf(timestamp), "v1," + sign("msg-1", timestamp, body))))
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(PointErrorCode.POINT_WEBHOOK_INVALID);
    }

    @Test
    @DisplayName("웹훅: 결제가 아닌 알림(빌링키 등)이나 다른 상점의 알림은 오류 없이 비어 있다")
    void 다루지_않는_알림() {
        long timestamp = NOW.getEpochSecond();
        byte[] billing = """
                {"type":"BillingKey.Issued","timestamp":"2026-12-04T03:00:00Z","data":{"storeId":"store-test","billingKey":"b-1"}}
                """.getBytes(StandardCharsets.UTF_8);
        byte[] otherStore = """
                {"type":"Transaction.Paid","timestamp":"2026-12-04T03:00:00Z","data":{"storeId":"store-other","paymentId":"point-1"}}
                """.getBytes(StandardCharsets.UTF_8);

        assertThat(gateway.readWebhook(new PgWebhook(billing, "msg-1", String.valueOf(timestamp),
                "v1," + sign("msg-1", timestamp, billing)))).isEmpty();
        assertThat(gateway.readWebhook(new PgWebhook(otherStore, "msg-2", String.valueOf(timestamp),
                "v1," + sign("msg-2", timestamp, otherStore)))).isEmpty();
    }

    private void assertInvalid(PgWebhook webhook) {
        assertThatThrownBy(() -> gateway.readWebhook(webhook))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(PointErrorCode.POINT_WEBHOOK_INVALID);
    }

    private static byte[] paidBody(String paymentId) {
        return ("{\"type\":\"Transaction.Paid\",\"timestamp\":\"2026-12-04T03:00:00Z\","
                + "\"data\":{\"storeId\":\"store-test\",\"paymentId\":\"" + paymentId + "\",\"transactionId\":\"tx-1\"}}")
                .getBytes(StandardCharsets.UTF_8);
    }

    /** Standard Webhooks 서명: base64(HMAC-SHA256(키, "{id}.{timestamp}.{본문}")) */
    private static String sign(String id, long timestamp, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(KEY, "HmacSHA256"));
            mac.update((id + "." + timestamp + ".").getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(mac.doFinal(body));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
