package com.trendizm.backend.point.adapter.out.pg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.point.application.exception.PointErrorCode;
import com.trendizm.backend.point.application.port.out.external.PgPayment;
import com.trendizm.backend.point.application.port.out.external.PgWebhook;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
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
        return gateway(apiSecret, webhookSecret, false);
    }

    private PortOnePaymentGateway gateway(String apiSecret, String webhookSecret, boolean liveChannelOnly) {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        return new PortOnePaymentGateway(builder, apiSecret, STORE_ID, webhookSecret, liveChannelOnly, BASE_URL,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static String paidPayment(String channelType) {
        return """
                {"status":"PAID","storeId":"store-test","amount":{"total":5000},"currency":"KRW",
                 "channel":{"type":"%s","key":"channel-key","pgProvider":"TOSSPAYMENTS","pgMerchantId":"m"}}
                """.formatted(channelType);
    }

    @Test
    @DisplayName("실연동 채널만 받도록 켜면 테스트 채널의 결제는 비어 있다(테스트 카드 결제로 포인트를 받지 못하게)")
    void 실연동만_켬_테스트_채널() {
        PortOnePaymentGateway liveOnly = gateway(API_SECRET, WEBHOOK_SECRET, true);
        server.expect(requestTo(BASE_URL + "/payments/point-1"))
                .andRespond(withSuccess(paidPayment("TEST"), MediaType.APPLICATION_JSON));

        assertThat(liveOnly.findPayment("point-1")).isEmpty();
    }

    @Test
    @DisplayName("실연동 채널만 받도록 켜면 실연동 채널의 결제는 그대로 나온다")
    void 실연동만_켬_실연동_채널() {
        PortOnePaymentGateway liveOnly = gateway(API_SECRET, WEBHOOK_SECRET, true);
        server.expect(requestTo(BASE_URL + "/payments/point-1"))
                .andRespond(withSuccess(paidPayment("LIVE"), MediaType.APPLICATION_JSON));

        assertThat(liveOnly.findPayment("point-1")).contains(new PgPayment("point-1", "PAID", 5000, "KRW"));
    }

    @Test
    @DisplayName("설정을 끄면(테스트 채널로 운영하는 동안) 테스트 채널의 결제도 나온다")
    void 실연동만_끔_테스트_채널() {
        server.expect(requestTo(BASE_URL + "/payments/point-1"))
                .andRespond(withSuccess(paidPayment("TEST"), MediaType.APPLICATION_JSON));

        assertThat(gateway.findPayment("point-1")).contains(new PgPayment("point-1", "PAID", 5000, "KRW"));
    }

    @Test
    @DisplayName("결제 취소: 금액·취소 가능 금액·사유·요청자를 보내고, SUCCEEDED·REQUESTED면 성공이다")
    void 결제_취소() {
        server.expect(requestTo(BASE_URL + "/payments/point-1/cancel"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "PortOne " + API_SECRET))
                .andExpect(content().json("""
                        {"storeId":"store-test","amount":700,"currentCancellableAmount":1000,
                         "reason":"회원 포인트 환불","requester":"CUSTOMER"}
                        """, JsonCompareMode.STRICT))
                .andRespond(withSuccess("""
                        {"cancellation":{"status":"SUCCEEDED","id":"c1","totalAmount":700}}
                        """, MediaType.APPLICATION_JSON));
        assertThat(gateway.cancelPayment("point-1", 700, 1000, "회원 포인트 환불", false)).isTrue();

        PortOnePaymentGateway another = gateway(API_SECRET, WEBHOOK_SECRET);
        server.expect(requestTo(BASE_URL + "/payments/point-2/cancel"))
                .andExpect(content().json("{\"requester\":\"ADMIN\"}", JsonCompareMode.LENIENT))
                .andRespond(withSuccess("{\"cancellation\":{\"status\":\"REQUESTED\"}}", MediaType.APPLICATION_JSON));
        assertThat(another.cancelPayment("point-2", 1000, 1000, "관리자 포인트 환불", true)).isFalse();
        server.verify();
    }

    @Test
    @DisplayName("결제 취소: 이미 취소됨·취소 가능 금액 불일치면 POINT_REFUND_ALREADY_CANCELLED, 그 밖의 4xx·PG사 오류(502)·FAILED면 거절, 서버 오류면 모름")
    void 결제_취소_실패() {
        for (String type : new String[] {"CANCELLABLE_AMOUNT_CONSISTENCY_BROKEN", "PAYMENT_ALREADY_CANCELLED"}) {
            PortOnePaymentGateway target = gateway(API_SECRET, WEBHOOK_SECRET);
            server.expect(requestTo(BASE_URL + "/payments/point-1/cancel")).andRespond(withStatus(HttpStatus.CONFLICT)
                    .contentType(MediaType.APPLICATION_JSON).body("{\"type\":\"" + type + "\"}"));
            assertCancelError(target, PointErrorCode.POINT_REFUND_ALREADY_CANCELLED);
        }

        PortOnePaymentGateway rejected = gateway(API_SECRET, WEBHOOK_SECRET);
        server.expect(requestTo(BASE_URL + "/payments/point-1/cancel")).andRespond(withStatus(HttpStatus.CONFLICT)
                .contentType(MediaType.APPLICATION_JSON).body("{\"type\":\"MAX_CANCEL_COUNT_REACHED\"}"));
        assertCancelError(rejected, PointErrorCode.POINT_REFUND_REJECTED);

        PortOnePaymentGateway pgError = gateway(API_SECRET, WEBHOOK_SECRET);
        server.expect(requestTo(BASE_URL + "/payments/point-1/cancel")).andRespond(withStatus(HttpStatus.BAD_GATEWAY)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"type\":\"PG_PROVIDER\",\"pgCode\":\"E01\",\"pgMessage\":\"카드사 오류\"}"));
        assertCancelError(pgError, PointErrorCode.POINT_REFUND_REJECTED);

        PortOnePaymentGateway failed = gateway(API_SECRET, WEBHOOK_SECRET);
        server.expect(requestTo(BASE_URL + "/payments/point-1/cancel"))
                .andRespond(withSuccess("{\"cancellation\":{\"status\":\"FAILED\"}}", MediaType.APPLICATION_JSON));
        assertCancelError(failed, PointErrorCode.POINT_REFUND_REJECTED);

        PortOnePaymentGateway down = gateway(API_SECRET, WEBHOOK_SECRET);
        server.expect(requestTo(BASE_URL + "/payments/point-1/cancel")).andRespond(withServerError());
        assertCancelError(down, PointErrorCode.POINT_PG_UNAVAILABLE);
    }

    private static void assertCancelError(PortOnePaymentGateway target, PointErrorCode errorCode) {
        assertThatThrownBy(() -> target.cancelPayment("point-1", 700, 1000, "회원 포인트 환불", false))
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(errorCode);
    }

    @Test
    @DisplayName("사전 등록: 상점 ID·금액·원화를 PortOne 헤더와 함께 보낸다")
    void 사전_등록() {
        server.expect(requestTo(BASE_URL + "/payments/point-1/pre-register"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "PortOne " + API_SECRET))
                .andExpect(content().json("""
                        {"storeId":"store-test","totalAmount":5000,"currency":"KRW"}
                        """, JsonCompareMode.STRICT))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        gateway.preRegister("point-1", 5000);
        server.verify();
    }

    @Test
    @DisplayName("사전 등록: 포트원이 거절하거나 API 시크릿이 없으면 POINT_PG_UNAVAILABLE")
    void 사전_등록_실패() {
        server.expect(requestTo(BASE_URL + "/payments/point-1/pre-register")).andRespond(withStatus(HttpStatus.CONFLICT));
        assertThatThrownBy(() -> gateway.preRegister("point-1", 5000))
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(PointErrorCode.POINT_PG_UNAVAILABLE);

        PortOnePaymentGateway unconfigured = gateway("", WEBHOOK_SECRET);
        assertThatThrownBy(() -> unconfigured.preRegister("point-1", 5000))
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(PointErrorCode.POINT_PG_UNAVAILABLE);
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
    @DisplayName("결제 조회: 취소된 금액(amount.cancelled)과 접수만 된 취소(REQUESTED)가 있는지 읽는다")
    void 결제_조회_취소_금액() {
        server.expect(requestTo(BASE_URL + "/payments/point-1")).andRespond(withSuccess("""
                {"status":"PARTIAL_CANCELLED","storeId":"store-test","amount":{"total":1000,"cancelled":700},
                 "currency":"KRW","cancellations":[{"status":"SUCCEEDED","totalAmount":700},{"status":"REQUESTED","totalAmount":300}]}
                """, MediaType.APPLICATION_JSON));

        assertThat(gateway.findPayment("point-1"))
                .contains(new PgPayment("point-1", "PARTIAL_CANCELLED", 1000, "KRW", 700, true));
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
