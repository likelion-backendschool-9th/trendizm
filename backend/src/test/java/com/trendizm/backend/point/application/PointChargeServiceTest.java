package com.trendizm.backend.point.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.point.application.dto.PointsChargesConfirmResponse;
import com.trendizm.backend.point.application.dto.PointsChargesResponse;
import com.trendizm.backend.point.application.exception.PointErrorCode;
import com.trendizm.backend.point.application.port.PointChargeService;
import com.trendizm.backend.point.application.port.PointHistoryFilter;
import com.trendizm.backend.point.application.port.PointService;
import com.trendizm.backend.point.application.port.out.external.PaymentGateway;
import com.trendizm.backend.point.application.port.out.external.PgPayment;
import com.trendizm.backend.point.application.port.out.PointChargeRepository;
import com.trendizm.backend.point.domain.enums.ChargeStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

/**
 * PG 충전. 포트원 연동(PaymentGateway)은 mock으로 바꾼다.
 * 결제 확인·웹훅은 트랜잭션 밖에서 PG를 조회하고 따로 커밋하므로 @Transactional을 붙이지 않고, 테스트가 끝나면 테이블을 비운다.
 */
@SpringBootTest
@Sql(statements = {"DELETE FROM point_lots", "DELETE FROM point_histories", "DELETE FROM point_wallets", "DELETE FROM point_charges"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
@DisplayName("PG 충전")
class PointChargeServiceTest {

    private static final Long USER = 1L;
    private static final Long OTHER = 2L;

    @Autowired
    private PointChargeService chargeService;

    @Autowired
    private PointService pointService;

    @Autowired
    private PointChargeRepository chargeRepository;

    @MockitoBean
    private PaymentGateway paymentGateway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        given(paymentGateway.isConfigured()).willReturn(true);
    }

    @Test
    @DisplayName("주문을 만들면 READY이고, 주문 번호는 서버가 만든다")
    void 주문_만들기() {
        PointsChargesResponse charge = chargeService.createCharge(USER, 5_000);

        assertThat(charge.status()).isEqualTo("READY");
        assertThat(charge.amount()).isEqualTo(5_000);
        assertThat(charge.orderId()).startsWith("point-").hasSizeLessThanOrEqualTo(64);
        assertThat(charge.orderName()).isEqualTo("트렌디즘 포인트 5,000P");
        assertThat(chargeService.createCharge(USER, 5_000).orderId()).isNotEqualTo(charge.orderId());
        // 결제창 금액을 바꾼 결제를 포트원이 막도록 금액을 미리 등록한다
        verify(paymentGateway).preRegister(charge.orderId(), 5_000);
    }

    @Test
    @DisplayName("PG 사전 등록에 실패하면 주문을 저장하지 않는다 (POINT_PG_UNAVAILABLE)")
    void 사전_등록_실패() {
        willThrow(new BusinessException(PointErrorCode.POINT_PG_UNAVAILABLE))
                .given(paymentGateway).preRegister(anyString(), anyLong());

        assertError(() -> chargeService.createCharge(USER, 5_000), PointErrorCode.POINT_PG_UNAVAILABLE);
        assertThat(jdbcTemplate.queryForObject("select count(*) from point_charges", Integer.class)).isZero();
    }

    @Test
    @DisplayName("금액이 1,000~100,000원이 아니거나 1,000원 단위가 아니면 POINT_CHARGE_INVALID_AMOUNT")
    void 금액_검사() {
        for (int amount : new int[] {0, 999, 1_500, 100_001, 101_000, -1_000}) {
            assertError(() -> chargeService.createCharge(USER, amount), PointErrorCode.POINT_CHARGE_INVALID_AMOUNT);
        }
        assertThat(chargeService.createCharge(USER, 1_000).status()).isEqualTo("READY");
        assertThat(chargeService.createCharge(USER, 100_000).status()).isEqualTo("READY");
    }

    @Test
    @DisplayName("PG 설정이 없으면 주문을 만들지 않는다 (POINT_PG_UNAVAILABLE)")
    void PG_설정_없음() {
        given(paymentGateway.isConfigured()).willReturn(false);
        assertError(() -> chargeService.createCharge(USER, 5_000), PointErrorCode.POINT_PG_UNAVAILABLE);
    }

    @Test
    @DisplayName("결제 확인: PG 결제가 PAID이고 금액이 같으면 포인트를 지급하고, 다시 확인해도 한 번만 지급한다")
    void 결제_확인() {
        String orderId = chargeService.createCharge(USER, 5_000).orderId();
        given(paymentGateway.findPayment(orderId)).willReturn(Optional.of(new PgPayment(orderId, "PAID", 5_000, "KRW")));

        PointsChargesConfirmResponse confirmed = chargeService.confirmCharge(USER, orderId);
        PointsChargesConfirmResponse again = chargeService.confirmCharge(USER, orderId);

        assertThat(confirmed.status()).isEqualTo("PAID");
        assertThat(confirmed.approvedAt()).isNotNull();
        assertThat(again.status()).isEqualTo("PAID");
        assertThat(pointService.getBalance(USER).balance()).isEqualTo(5_000);
        assertThat(pointService.getHistories(USER, PointHistoryFilter.CHARGE, 0, 10).content())
                .singleElement()
                .satisfies(history -> {
                    assertThat(history.type()).isEqualTo("CHARGE");
                    assertThat(history.amount()).isEqualTo(5_000);
                    assertThat(history.balanceAfter()).isEqualTo(5_000);
                });
    }

    @Test
    @DisplayName("결제 확인: 결제 금액이 주문과 다르면(결제창 금액 조작) 지급하지 않고 FAILED, POINT_CHARGE_FAILED")
    void 금액_불일치() {
        String orderId = chargeService.createCharge(USER, 50_000).orderId();
        given(paymentGateway.findPayment(orderId)).willReturn(Optional.of(new PgPayment(orderId, "PAID", 1_000, "KRW")));

        assertError(() -> chargeService.confirmCharge(USER, orderId), PointErrorCode.POINT_CHARGE_FAILED);
        assertThat(chargeRepository.findByOrderId(orderId).orElseThrow().getStatus()).isEqualTo(ChargeStatus.FAILED);
        assertThat(pointService.getBalance(USER).balance()).isZero();
    }

    @Test
    @DisplayName("결제 확인: 원화가 아닌 결제도 지급하지 않는다")
    void 통화_불일치() {
        String orderId = chargeService.createCharge(USER, 5_000).orderId();
        given(paymentGateway.findPayment(orderId)).willReturn(Optional.of(new PgPayment(orderId, "PAID", 5_000, "USD")));

        assertError(() -> chargeService.confirmCharge(USER, orderId), PointErrorCode.POINT_CHARGE_FAILED);
        assertThat(pointService.getBalance(USER).balance()).isZero();
    }

    @Test
    @DisplayName("결제 확인: 아직 결제 전이거나 PG에 없으면 POINT_CHARGE_NOT_PAID이고 READY로 남는다. 취소면 FAILED")
    void 결제_전과_취소() {
        String pending = chargeService.createCharge(USER, 5_000).orderId();
        given(paymentGateway.findPayment(pending)).willReturn(Optional.of(new PgPayment(pending, "READY", 5_000, "KRW")));
        assertError(() -> chargeService.confirmCharge(USER, pending), PointErrorCode.POINT_CHARGE_NOT_PAID);
        assertThat(chargeRepository.findByOrderId(pending).orElseThrow().getStatus()).isEqualTo(ChargeStatus.READY);

        String missing = chargeService.createCharge(USER, 5_000).orderId();
        given(paymentGateway.findPayment(missing)).willReturn(Optional.empty());
        assertError(() -> chargeService.confirmCharge(USER, missing), PointErrorCode.POINT_CHARGE_NOT_PAID);

        String cancelled = chargeService.createCharge(USER, 5_000).orderId();
        given(paymentGateway.findPayment(cancelled))
                .willReturn(Optional.of(new PgPayment(cancelled, "CANCELLED", 5_000, "KRW")));
        assertError(() -> chargeService.confirmCharge(USER, cancelled), PointErrorCode.POINT_CHARGE_FAILED);
        assertThat(chargeRepository.findByOrderId(cancelled).orElseThrow().getStatus()).isEqualTo(ChargeStatus.FAILED);
        assertThat(pointService.getBalance(USER).balance()).isZero();
    }

    @Test
    @DisplayName("결제 확인: 결제 시도가 실패하면 POINT_CHARGE_FAILED지만 주문은 READY로 남고, 같은 주문으로 다시 결제에 성공하면 한 번 지급한다")
    void 실패_뒤_다시_결제() {
        String orderId = chargeService.createCharge(USER, 5_000).orderId();
        given(paymentGateway.findPayment(orderId)).willReturn(
                Optional.of(new PgPayment(orderId, "FAILED", 5_000, "KRW")),
                Optional.of(new PgPayment(orderId, "PAID", 5_000, "KRW")));

        assertError(() -> chargeService.confirmCharge(USER, orderId), PointErrorCode.POINT_CHARGE_FAILED);
        assertThat(chargeRepository.findByOrderId(orderId).orElseThrow().getStatus()).isEqualTo(ChargeStatus.READY);

        assertThat(chargeService.confirmCharge(USER, orderId).status()).isEqualTo("PAID");
        assertThat(chargeService.confirmCharge(USER, orderId).status()).isEqualTo("PAID");
        assertThat(pointService.getBalance(USER).balance()).isEqualTo(5_000);
        assertThat(pointService.getHistories(USER, PointHistoryFilter.CHARGE, 0, 10).content()).hasSize(1);
    }

    @Test
    @DisplayName("웹훅: 결제 시도 실패 알림 뒤 같은 주문의 결제 성공 알림이 오면 한 번 지급한다")
    void 웹훅_실패_뒤_다시_결제() {
        String orderId = chargeService.createCharge(USER, 5_000).orderId();
        given(paymentGateway.readWebhook(any())).willReturn(Optional.of(orderId));
        given(paymentGateway.findPayment(orderId)).willReturn(
                Optional.of(new PgPayment(orderId, "FAILED", 5_000, "KRW")),
                Optional.of(new PgPayment(orderId, "PAID", 5_000, "KRW")));

        chargeService.handleWebhook("{}".getBytes(), "msg-failed", "1", "v1,sig");
        assertThat(chargeRepository.findByOrderId(orderId).orElseThrow().getStatus()).isEqualTo(ChargeStatus.READY);
        assertThat(pointService.getBalance(USER).balance()).isZero();

        chargeService.handleWebhook("{}".getBytes(), "msg-paid", "1", "v1,sig");
        chargeService.handleWebhook("{}".getBytes(), "msg-paid", "1", "v1,sig");
        assertThat(chargeRepository.findByOrderId(orderId).orElseThrow().getStatus()).isEqualTo(ChargeStatus.PAID);
        assertThat(pointService.getBalance(USER).balance()).isEqualTo(5_000);
        assertThat(pointService.getHistories(USER, PointHistoryFilter.CHARGE, 0, 10).content()).hasSize(1);
    }

    @Test
    @DisplayName("결제 확인: 다른 회원의 주문이거나 없는 주문이면 POINT_CHARGE_NOT_FOUND이고 PG를 조회하지 않는다")
    void 다른_회원의_주문() {
        String orderId = chargeService.createCharge(USER, 5_000).orderId();

        assertError(() -> chargeService.confirmCharge(OTHER, orderId), PointErrorCode.POINT_CHARGE_NOT_FOUND);
        assertError(() -> chargeService.confirmCharge(USER, "point-none"), PointErrorCode.POINT_CHARGE_NOT_FOUND);
        verify(paymentGateway, never()).findPayment(any());
    }

    @Test
    @DisplayName("웹훅: 서명이 확인된 결제 알림이면 PG에 다시 조회해 지급한다. 같은 알림이 다시 와도 한 번만 지급한다")
    void 웹훅으로_지급() {
        String orderId = chargeService.createCharge(USER, 3_000).orderId();
        byte[] body = "{}".getBytes();
        given(paymentGateway.readWebhook(any())).willReturn(Optional.of(orderId));
        given(paymentGateway.findPayment(orderId)).willReturn(Optional.of(new PgPayment(orderId, "PAID", 3_000, "KRW")));

        chargeService.handleWebhook(body, "msg-1", "1", "v1,sig");
        chargeService.handleWebhook(body, "msg-1", "1", "v1,sig");

        assertThat(pointService.getBalance(USER).balance()).isEqualTo(3_000);
        // 웹훅이 먼저 처리했어도 화면의 결제 확인은 성공한다
        assertThat(chargeService.confirmCharge(USER, orderId).status()).isEqualTo("PAID");
        assertThat(pointService.getBalance(USER).balance()).isEqualTo(3_000);
    }

    @Test
    @DisplayName("웹훅: 우리 주문이 아닌 결제나 결제가 아닌 알림이면 아무것도 하지 않고, 서명이 틀리면 오류를 그대로 낸다")
    void 웹훅_무시와_거절() {
        given(paymentGateway.readWebhook(any())).willReturn(Optional.of("not-ours"), Optional.empty());
        chargeService.handleWebhook("{}".getBytes(), "msg-1", "1", "v1,sig");
        chargeService.handleWebhook("{}".getBytes(), "msg-2", "1", "v1,sig");
        verify(paymentGateway, never()).findPayment(any());

        given(paymentGateway.readWebhook(any())).willThrow(new BusinessException(PointErrorCode.POINT_WEBHOOK_INVALID));
        assertError(() -> chargeService.handleWebhook("{}".getBytes(), "msg-3", "1", "v1,bad"),
                PointErrorCode.POINT_WEBHOOK_INVALID);
    }

    @Test
    @DisplayName("결제 확인과 웹훅이 동시에 여러 번 와도 포인트는 한 번만 지급한다")
    void 동시_지급() throws Exception {
        String orderId = chargeService.createCharge(USER, 10_000).orderId();
        given(paymentGateway.readWebhook(any())).willReturn(Optional.of(orderId));
        given(paymentGateway.findPayment(orderId)).willReturn(Optional.of(new PgPayment(orderId, "PAID", 10_000, "KRW")));

        List<Callable<Void>> requests = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            requests.add(() -> {
                chargeService.confirmCharge(USER, orderId);
                return null;
            });
            requests.add(() -> {
                chargeService.handleWebhook("{}".getBytes(), "msg", "1", "v1,sig");
                return null;
            });
        }
        assertThat(runConcurrently(requests)).isEmpty();

        assertThat(pointService.getBalance(USER).balance()).isEqualTo(10_000);
        assertThat(pointService.getHistories(USER, PointHistoryFilter.CHARGE, 0, 10).content()).hasSize(1);
    }

    private static void assertError(ThrowingCallable call, ErrorCode errorCode) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(errorCode);
    }

    /** 모든 요청을 한꺼번에 출발시키고, 실패한 요청의 예외를 모은다 */
    private static List<Throwable> runConcurrently(List<? extends Callable<?>> requests) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(requests.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (Callable<?> request : requests) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return request.call();
                }));
            }
            start.countDown();
            List<Throwable> failures = new ArrayList<>();
            for (Future<?> future : futures) {
                try {
                    future.get(30, TimeUnit.SECONDS);
                } catch (java.util.concurrent.ExecutionException e) {
                    failures.add(e.getCause());
                }
            }
            return failures;
        } finally {
            executor.shutdownNow();
        }
    }
}
