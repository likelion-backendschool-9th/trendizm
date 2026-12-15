package com.trendizm.backend.point.adapter.out.pg;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.point.application.exception.PointErrorCode;
import com.trendizm.backend.point.application.port.out.external.PaymentGateway;
import com.trendizm.backend.point.application.port.out.external.PgPayment;
import com.trendizm.backend.point.application.port.out.external.PgWebhook;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 포트원 V2 연동.
 * - 결제 조회: GET https://api.portone.io/payments/{paymentId}, 헤더 Authorization: PortOne {API 시크릿}
 * - 결제 취소(일부 환불): POST /payments/{paymentId}/cancel. amount를 주면 그만큼만 취소한다
 * - 결제 정보 사전 등록: POST /payments/{paymentId}/pre-register. 금액·통화를 미리 알려 두면 다른 금액의 결제를 포트원 결제창이 막는다
 * - 웹훅: Standard Webhooks 규격. 서명 = base64(HMAC-SHA256(키, "{webhook-id}.{webhook-timestamp}.{원문 본문}")),
 *   webhook-signature 헤더는 "v1,서명"을 공백으로 이어 붙인 목록이다(시크릿 교체 중에는 여러 개).
 * 고정 주소의 외부 API라 SafeHttpClient가 아니라 RestClient로 부른다(AGENTS.md).
 * 설정: trendizm.portone.*(운영: 환경 변수 TRENDIZM_PORTONE_*)나 루트 .env의 PG_PORTONE_*.
 */
@Slf4j
@Component
public class PortOnePaymentGateway implements PaymentGateway {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);
    /** 웹훅 시각이 지금과 이만큼 넘게 차이 나면 거절한다(가로챈 요청을 나중에 다시 보내는 공격 방지) */
    static final Duration WEBHOOK_TOLERANCE = Duration.ofMinutes(5);
    private static final String SECRET_PREFIX = "whsec_";
    private static final String SIGNATURE_VERSION = "v1,";
    private static final String LIVE_CHANNEL = "LIVE";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final RestClient restClient;
    private final String apiSecret;
    private final String storeId;
    /** 웹훅 서명 키. 시크릿이 없으면 null이고 모든 웹훅을 거절한다 */
    private final byte[] webhookKey;
    /** 켜면 실연동(LIVE) 채널의 결제만 인정한다. 테스트 채널 키는 브라우저에 공개되므로, 실연동으로 바꾼 뒤 테스트 결제로 포인트를 받지 못하게 한다 */
    private final boolean liveChannelOnly;
    private final Clock clock;

    @Autowired
    public PortOnePaymentGateway(
            @Value("${trendizm.portone.api-secret:${PG_PORTONE_SECRET:}}") String apiSecret,
            @Value("${trendizm.portone.store-id:${PG_PORTONE_STORE_ID:}}") String storeId,
            @Value("${trendizm.portone.webhook-secret:${PG_PORTONE_WEBHOOK_SECRET:}}") String webhookSecret,
            @Value("${trendizm.portone.channel-type-live:${PG_PORTONE_CHANNEL_TYPE_LIVE:false}}") boolean liveChannelOnly,
            @Value("${trendizm.portone.base-url:https://api.portone.io}") String baseUrl) {
        this(RestClient.builder().requestFactory(requestFactory()), apiSecret, storeId, webhookSecret, liveChannelOnly,
                baseUrl, Clock.systemUTC());
    }

    /** 테스트에서 MockRestServiceServer를 붙인 builder와 고정 시계를 넘긴다 */
    PortOnePaymentGateway(RestClient.Builder builder, String apiSecret, String storeId, String webhookSecret,
                          boolean liveChannelOnly, String baseUrl, Clock clock) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.apiSecret = apiSecret == null ? "" : apiSecret.strip();
        this.storeId = storeId == null ? "" : storeId.strip();
        this.webhookKey = webhookKey(webhookSecret);
        this.liveChannelOnly = liveChannelOnly;
        this.clock = clock;
    }

    private static JdkClientHttpRequestFactory requestFactory() {
        HttpClient client = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(READ_TIMEOUT);
        return factory;
    }

    /**
     * Standard Webhooks 시크릿은 "whsec_" 뒤가 base64다. 서버 설정값이라 JDK 디코더를 써도 된다
     * (AGENTS.md의 Java4Shell 규칙은 요청 값 디코딩을 막는다). base64가 아니면 글자 그대로 키로 쓴다.
     * 복사할 때 공백이 섞이는 등으로 이렇게 되면 모든 웹훅이 서명 불일치가 되므로 시작할 때 경고를 남긴다.
     */
    private static byte[] webhookKey(String secret) {
        String value = secret == null ? "" : secret.strip();
        if (value.isEmpty()) {
            return null;
        }
        String encoded = value.startsWith(SECRET_PREFIX) ? value.substring(SECRET_PREFIX.length()) : value;
        try {
            return Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException e) {
            log.warn("웹훅 시크릿을 base64로 읽지 못해 글자 그대로 키로 씀. 값에 공백·줄바꿈이 섞였는지 확인하세요");
            return value.getBytes(StandardCharsets.UTF_8);
        }
    }

    @Override
    public boolean isConfigured() {
        return !apiSecret.isEmpty();
    }

    @Override
    public void preRegister(String paymentId, long totalAmount) {
        if (!isConfigured()) {
            throw new BusinessException(PointErrorCode.POINT_PG_UNAVAILABLE);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        if (!storeId.isEmpty()) {
            body.put("storeId", storeId);
        }
        body.put("totalAmount", totalAmount);
        body.put("currency", "KRW");
        try {
            restClient.post()
                    .uri("/payments/{paymentId}/pre-register", paymentId)
                    .header(HttpHeaders.AUTHORIZATION, "PortOne " + apiSecret)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(JSON.writeValueAsString(body))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            log.warn("포트원 결제 사전 등록 실패 paymentId={} status={}", paymentId, e.getStatusCode().value());
            throw new BusinessException(PointErrorCode.POINT_PG_UNAVAILABLE);
        } catch (RestClientException | JacksonException e) {
            log.warn("포트원 결제 사전 등록 연결 실패 paymentId={}: {}", paymentId, e.getMessage());
            throw new BusinessException(PointErrorCode.POINT_PG_UNAVAILABLE);
        }
    }

    /** 이미 누가 취소했다는 뜻일 수 있는 취소 오류. 거절로 보고 포인트를 되돌리면 돈과 포인트를 둘 다 줄 수 있다 */
    private static final Set<String> ALREADY_CANCELLED_ERRORS =
            Set.of("PAYMENT_ALREADY_CANCELLED", "CANCELLABLE_AMOUNT_CONSISTENCY_BROKEN");
    /** PG사가 오류를 돌려준 경우(502). 취소되지 않은 것이 확실하다 */
    private static final String PG_PROVIDER_ERROR = "PG_PROVIDER";

    @Override
    public boolean cancelPayment(String paymentId, int amount, int cancellableAmount, String reason, boolean byAdmin) {
        if (!isConfigured()) {
            throw new BusinessException(PointErrorCode.POINT_PG_UNAVAILABLE);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        if (!storeId.isEmpty()) {
            body.put("storeId", storeId);
        }
        body.put("amount", amount);
        // PG가 아는 취소 가능 금액과 다르면 취소하지 않는다(그사이 콘솔에서 취소한 경우 등)
        body.put("currentCancellableAmount", cancellableAmount);
        body.put("reason", reason);
        body.put("requester", byAdmin ? "ADMIN" : "CUSTOMER");
        JsonNode response;
        try {
            String text = restClient.post()
                    .uri("/payments/{paymentId}/cancel", paymentId)
                    .header(HttpHeaders.AUTHORIZATION, "PortOne " + apiSecret)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(JSON.writeValueAsString(body))
                    .retrieve()
                    .body(String.class);
            response = JSON.readTree(text == null ? "" : text);
        } catch (RestClientResponseException e) {
            JsonNode error = errorBody(e.getResponseBodyAsString());
            String type = error.path("type").asString("");
            if (ALREADY_CANCELLED_ERRORS.contains(type)) {
                log.warn("포트원 결제 취소: 이미 취소된 결제 paymentId={} type={}", paymentId, type);
                throw new BusinessException(PointErrorCode.POINT_REFUND_ALREADY_CANCELLED);
            }
            if (e.getStatusCode().is4xxClientError() || PG_PROVIDER_ERROR.equals(type)) {
                log.warn("포트원 결제 취소 거절 paymentId={} status={} type={} pgCode={} pgMessage={}", paymentId,
                        e.getStatusCode().value(), type, error.path("pgCode").asString(""),
                        error.path("pgMessage").asString(""));
                throw new BusinessException(PointErrorCode.POINT_REFUND_REJECTED);
            }
            log.error("포트원 결제 취소 실패(취소 여부 모름) paymentId={} status={} type={}", paymentId,
                    e.getStatusCode().value(), type);
            throw new BusinessException(PointErrorCode.POINT_PG_UNAVAILABLE);
        } catch (RestClientException | JacksonException e) {
            log.error("포트원 결제 취소 연결 실패(취소 여부 모름) paymentId={}: {}", paymentId, e.getMessage());
            throw new BusinessException(PointErrorCode.POINT_PG_UNAVAILABLE);
        }
        // SUCCEEDED는 취소 완료, REQUESTED는 PG가 접수해 처리 중(나중에 결제를 조회해 마무리한다), FAILED는 거절이다
        String status = response.path("cancellation").path("status").asString("");
        if ("FAILED".equals(status)) {
            log.warn("포트원 결제 취소 실패 응답 paymentId={}", paymentId);
            throw new BusinessException(PointErrorCode.POINT_REFUND_REJECTED);
        }
        if ("REQUESTED".equals(status)) {
            log.info("포트원 결제 취소 접수(처리 중) paymentId={}", paymentId);
            return false;
        }
        return true;
    }

    /** 오류 본문(type, message, pgCode, pgMessage). 읽지 못하면 빈 객체 */
    private static JsonNode errorBody(String body) {
        try {
            return JSON.readTree(body == null || body.isBlank() ? "{}" : body);
        } catch (JacksonException e) {
            return JSON.createObjectNode();
        }
    }

    @Override
    public Optional<PgPayment> findPayment(String paymentId) {
        if (!isConfigured()) {
            throw new BusinessException(PointErrorCode.POINT_PG_UNAVAILABLE);
        }
        JsonNode payment;
        try {
            String body = restClient.get()
                    .uri("/payments/{paymentId}", paymentId)
                    .header(HttpHeaders.AUTHORIZATION, "PortOne " + apiSecret)
                    .retrieve()
                    .body(String.class);
            payment = JSON.readTree(body == null ? "" : body);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)) {
                return Optional.empty();
            }
            log.warn("포트원 결제 조회 실패 paymentId={} status={}", paymentId, e.getStatusCode().value());
            throw new BusinessException(PointErrorCode.POINT_PG_UNAVAILABLE);
        } catch (RestClientException | JacksonException e) {
            log.warn("포트원 결제 조회 연결 실패 paymentId={}: {}", paymentId, e.getMessage());
            throw new BusinessException(PointErrorCode.POINT_PG_UNAVAILABLE);
        }
        if (!ourStore(payment.path("storeId").asString(""))) {
            log.warn("다른 상점의 결제 paymentId={}", paymentId);
            return Optional.empty();
        }
        String channelType = payment.path("channel").path("type").asString("");
        if (liveChannelOnly && !LIVE_CHANNEL.equals(channelType)) {
            log.warn("실연동이 아닌 채널의 결제 paymentId={} channelType={}", paymentId, channelType);
            return Optional.empty();
        }
        boolean cancelPending = false;
        for (JsonNode cancellation : payment.path("cancellations")) {
            cancelPending |= "REQUESTED".equals(cancellation.path("status").asString(""));
        }
        return Optional.of(new PgPayment(paymentId, payment.path("status").asString(""),
                payment.path("amount").path("total").asLong(-1), payment.path("currency").asString(""),
                payment.path("amount").path("cancelled").asLong(0), cancelPending));
    }

    @Override
    public Optional<String> readWebhook(PgWebhook webhook) {
        if (webhookKey == null) {
            log.warn("웹훅 시크릿이 설정되지 않아 웹훅을 거절함");
            throw invalid();
        }
        if (webhook.body() == null || webhook.id() == null || webhook.timestamp() == null || webhook.signature() == null) {
            throw invalid();
        }
        long timestamp;
        try {
            timestamp = Long.parseLong(webhook.timestamp().strip());
        } catch (NumberFormatException e) {
            throw invalid();
        }
        if (Math.abs(clock.instant().getEpochSecond() - timestamp) > WEBHOOK_TOLERANCE.toSeconds()) {
            log.warn("오래된 웹훅 webhook-id={}", webhook.id());
            throw invalid();
        }
        if (!signatureMatches(webhook, timestamp)) {
            log.warn("웹훅 서명 불일치 webhook-id={}", webhook.id());
            throw invalid();
        }

        JsonNode event;
        try {
            event = JSON.readTree(webhook.body());
        } catch (JacksonException e) {
            throw invalid();
        }
        String type = event.path("type").asString("");
        JsonNode data = event.path("data");
        String paymentId = data.path("paymentId").asString("");
        // 결제 알림만 다룬다. 빌링키 같은 다른 알림과 모르는 종류는 오류 없이 무시한다(포트원 권장)
        if (!type.startsWith("Transaction.") || paymentId.isBlank() || !ourStore(data.path("storeId").asString(""))) {
            // 콘솔의 웹훅 버전이 다르면 모든 알림이 여기로 오므로, 조용히 묻히지 않게 남긴다
            log.info("처리하지 않는 웹훅 무시 webhook-id={} type={}", webhook.id(), type);
            return Optional.empty();
        }
        return Optional.of(paymentId);
    }

    /** 서명한 원문 "{id}.{timestamp}.{본문}"으로 다시 계산해 헤더의 v1 서명 중 하나와 같은지 본다 */
    private boolean signatureMatches(PgWebhook webhook, long timestamp) {
        byte[] expected;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookKey, "HmacSHA256"));
            mac.update((webhook.id() + "." + timestamp + ".").getBytes(StandardCharsets.UTF_8));
            // 헤더의 서명을 디코딩하지 않고, 계산한 값을 인코딩해서 글자끼리 비교한다(요청 값에 JDK 디코더를 쓰지 않는다)
            expected = Base64.getEncoder().encode(mac.doFinal(webhook.body()));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256을 쓸 수 없습니다.", e);
        }
        for (String candidate : webhook.signature().strip().split(" +")) {
            if (candidate.startsWith(SIGNATURE_VERSION) && MessageDigest.isEqual(
                    candidate.substring(SIGNATURE_VERSION.length()).getBytes(StandardCharsets.US_ASCII), expected)) {
                return true;
            }
        }
        return false;
    }

    /** 상점 ID를 설정했고 응답에도 있으면 같아야 한다 */
    private boolean ourStore(String responseStoreId) {
        return storeId.isEmpty() || responseStoreId.isBlank() || storeId.equals(responseStoreId);
    }

    private static BusinessException invalid() {
        return new BusinessException(PointErrorCode.POINT_WEBHOOK_INVALID);
    }
}
