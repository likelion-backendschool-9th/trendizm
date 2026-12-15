package com.trendizm.backend.point.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.point.application.dto.PointsChargeRefundResponse;
import com.trendizm.backend.point.application.dto.PointsChargesRefundableResponse;
import com.trendizm.backend.point.application.dto.PointsChargesResponse;
import com.trendizm.backend.point.application.dto.PointsResponse;
import com.trendizm.backend.point.application.dto.command.UnlockPaymentCommand;
import com.trendizm.backend.point.application.exception.PointErrorCode;
import com.trendizm.backend.point.application.port.PointChargeService;
import com.trendizm.backend.point.application.port.PointHistoryFilter;
import com.trendizm.backend.point.application.port.PointService;
import com.trendizm.backend.point.application.port.out.external.PaymentGateway;
import com.trendizm.backend.point.application.port.out.external.PgPayment;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

/**
 * 포인트 묶음(무료 포인트 먼저 쓰기, 1년 소멸)과 충전 환불(쓰고 남은 만큼만).
 * 환불·소멸은 트랜잭션 밖에서 단계별로 커밋하므로 @Transactional을 붙이지 않고, 테스트가 끝나면 테이블을 비운다.
 * 시각은 Clock mock으로 정한다.
 */
@SpringBootTest
@Sql(statements = {"DELETE FROM point_lots", "DELETE FROM point_histories", "DELETE FROM point_wallets",
        "DELETE FROM point_charges"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
@DisplayName("포인트 묶음과 환불")
class PointLotFlowTest {

    private static final Long USER = 1L;
    private static final Long OTHER = 2L;
    private static final Instant START = Instant.parse("2026-12-06T03:00:00Z");

    @Autowired
    private PointService pointService;

    @Autowired
    private PointChargeService chargeService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private PaymentGateway paymentGateway;

    @MockitoBean
    private Clock clock;

    private Instant now = START;
    private final AtomicLong unlockIds = new AtomicLong(1_000);
    private final AtomicLong ratingIds = new AtomicLong(2_000);

    @BeforeEach
    void setUp() {
        given(paymentGateway.isConfigured()).willReturn(true);
        given(clock.instant()).willAnswer(invocation -> now);
        given(clock.getZone()).willReturn(ZoneOffset.UTC);
        given(paymentGateway.cancelPayment(anyString(), anyInt(), anyInt(), anyString(), anyBoolean())).willReturn(true);
    }

    @Test
    @DisplayName("쓸 때는 무료 포인트(먼저 만료되는 것)부터, 그다음 먼저 충전한 포인트부터 뺀다")
    void 쓰는_순서() {
        reward(USER, 500);
        Long first = paidCharge(USER, 1_000);
        Long second = paidCharge(USER, 1_000);

        unlock(USER, 700);

        assertThat(pointService.getBalance(USER).balance()).isEqualTo(1_800);
        assertThat(refundable(USER)).containsEntry(first, 800).containsEntry(second, 1_000);
    }

    @Test
    @DisplayName("환불: 무료 500P + 충전 1,000P에서 300P를 쓰면 무료에서 빠지므로 1,000원을 환불한다")
    void 무료를_먼저_쓴_환불() {
        reward(USER, 500);
        Long chargeId = paidCharge(USER, 1_000);
        unlock(USER, 300);

        PointsChargeRefundResponse refunded = chargeService.refund(USER, chargeId);

        assertThat(refunded.status()).isEqualTo("REFUNDED");
        assertThat(refunded.refundedAmount()).isEqualTo(1_000);
        assertThat(refunded.refundedAt()).isNotNull();
        verify(paymentGateway).cancelPayment(refunded.orderId(), 1_000, 1_000, "회원 포인트 환불(남은 포인트)", false);
        assertThat(pointService.getBalance(USER).balance()).isEqualTo(200);
        assertThat(histories(USER, PointHistoryFilter.CHARGE).getFirst())
                .satisfies(history -> {
                    assertThat(history.type()).isEqualTo("REFUND");
                    assertThat(history.amount()).isEqualTo(-1_000);
                    assertThat(history.balanceAfter()).isEqualTo(200);
                });
        assertThat(chargeService.getRefundableCharges(USER)).isEmpty();
    }

    @Test
    @DisplayName("환불: 충전 포인트를 일부 썼으면 남은 만큼만 일부 환불한다")
    void 일부_환불() {
        Long chargeId = paidCharge(USER, 1_000);
        unlock(USER, 300);

        PointsChargeRefundResponse refunded = chargeService.refund(USER, chargeId);

        assertThat(refunded.refundedAmount()).isEqualTo(700);
        verify(paymentGateway).cancelPayment(anyString(), eq(700), eq(1_000), anyString(), eq(false));
        assertThat(pointService.getBalance(USER).balance()).isZero();
    }

    @Test
    @DisplayName("환불: 이미 환불했거나 남은 포인트가 없거나 다른 회원의 충전이면 환불하지 않는다")
    void 환불할_수_없는_경우() {
        Long chargeId = paidCharge(USER, 1_000);
        chargeService.refund(USER, chargeId);
        assertError(() -> chargeService.refund(USER, chargeId), PointErrorCode.POINT_REFUND_NOT_ALLOWED);

        Long spent = paidCharge(USER, 1_000);
        unlock(USER, 1_000);
        assertError(() -> chargeService.refund(USER, spent), PointErrorCode.POINT_REFUND_NOTHING);

        Long others = paidCharge(OTHER, 1_000);
        assertError(() -> chargeService.refund(USER, others), PointErrorCode.POINT_CHARGE_NOT_FOUND);
        assertThat(pointService.getBalance(OTHER).balance()).isEqualTo(1_000);
    }

    @Test
    @DisplayName("환불: 결제 후 7일이 지나면 회원은 환불할 수 없고, 관리자는 할 수 있다")
    void 환불_기간() {
        Long chargeId = paidCharge(USER, 1_000);
        now = START.plus(Duration.ofDays(7));

        assertError(() -> chargeService.refund(USER, chargeId), PointErrorCode.POINT_REFUND_PERIOD_EXPIRED);
        assertThat(chargeService.getRefundableCharges(USER)).isEmpty();

        assertThat(chargeService.refundByAdmin(chargeId, 900L, "회원 요청으로 기간 지난 환불").refundedAmount())
                .isEqualTo(1_000);
        verify(paymentGateway).cancelPayment(anyString(), eq(1_000), eq(1_000), eq("관리자 포인트 환불"), eq(true));
    }

    @Test
    @DisplayName("환불: PG가 거절하면 빼 둔 포인트를 되돌리고(REFUND_CANCEL) 다시 환불할 수 있다. 내역 잔액은 이어진다")
    void PG_거절() {
        Long chargeId = paidCharge(USER, 1_000);
        willThrow(new BusinessException(PointErrorCode.POINT_REFUND_REJECTED))
                .given(paymentGateway).cancelPayment(anyString(), anyInt(), anyInt(), anyString(), anyBoolean());

        assertError(() -> chargeService.refund(USER, chargeId), PointErrorCode.POINT_REFUND_REJECTED);

        assertThat(pointService.getBalance(USER).balance()).isEqualTo(1_000);
        assertThat(refundable(USER)).containsEntry(chargeId, 1_000);
        assertThat(histories(USER, PointHistoryFilter.CHARGE))
                .extracting(PointsResponse::type, PointsResponse::amount, PointsResponse::balanceAfter)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("REFUND_CANCEL", 1_000, 1_000),
                        org.assertj.core.groups.Tuple.tuple("REFUND", -1_000, 0),
                        org.assertj.core.groups.Tuple.tuple("CHARGE", 1_000, 1_000));
    }

    @Test
    @DisplayName("환불: PG 응답을 알 수 없으면 포인트를 뺀 채(REFUND 내역) 환불 중으로 두고, 다시 조회해 취소됐으면 마무리한다")
    void PG_응답_모름_뒤_마무리() {
        Long chargeId = paidCharge(USER, 1_000);
        String orderId = orderIdOf(chargeId);
        willThrow(new BusinessException(PointErrorCode.POINT_PG_UNAVAILABLE))
                .given(paymentGateway).cancelPayment(anyString(), anyInt(), anyInt(), anyString(), anyBoolean());

        assertError(() -> chargeService.refund(USER, chargeId), PointErrorCode.POINT_PG_UNAVAILABLE);
        assertThat(pointService.getBalance(USER).balance()).isZero();
        assertThat(histories(USER, PointHistoryFilter.CHARGE).getFirst().type()).isEqualTo("REFUND");
        assertError(() -> chargeService.refund(USER, chargeId), PointErrorCode.POINT_REFUND_NOT_ALLOWED);

        given(paymentGateway.findPayment(orderId)).willReturn(Optional.of(
                new PgPayment(orderId, "CANCELLED", 1_000, "KRW", 1_000, false)));
        PointsChargesResponse resolved = chargeService.resolvePendingRefund(chargeId);

        assertThat(resolved.status()).isEqualTo("REFUNDED");
        assertThat(pointService.getBalance(USER).balance()).isZero();
    }

    @Test
    @DisplayName("환불: 환불 중인데 PG에 취소된 것이 없으면 포인트를 되돌린다")
    void 환불_중_취소_없음() {
        Long chargeId = paidCharge(USER, 1_000);
        String orderId = orderIdOf(chargeId);
        willThrow(new BusinessException(PointErrorCode.POINT_PG_UNAVAILABLE))
                .given(paymentGateway).cancelPayment(anyString(), anyInt(), anyInt(), anyString(), anyBoolean());
        assertError(() -> chargeService.refund(USER, chargeId), PointErrorCode.POINT_PG_UNAVAILABLE);

        given(paymentGateway.findPayment(orderId)).willReturn(Optional.of(
                new PgPayment(orderId, "PAID", 1_000, "KRW", 0, false)));
        PointsChargesResponse resolved = chargeService.resolvePendingRefund(chargeId);

        assertThat(resolved.status()).isEqualTo("PAID");
        assertThat(resolved.refundedAmount()).isZero();
        assertThat(pointService.getBalance(USER).balance()).isEqualTo(1_000);
        assertThat(refundable(USER)).containsEntry(chargeId, 1_000);
    }

    @Test
    @DisplayName("환불: PG가 이미 취소된 결제라고 하면 다시 조회해 같은 금액이면 마무리, 0이면 되돌리기, 다르면 환불 중으로 둔다")
    void 이미_취소된_결제() {
        willThrow(new BusinessException(PointErrorCode.POINT_REFUND_ALREADY_CANCELLED))
                .given(paymentGateway).cancelPayment(anyString(), anyInt(), anyInt(), anyString(), anyBoolean());

        Long same = paidCharge(USER, 1_000);
        given(paymentGateway.findPayment(orderIdOf(same))).willReturn(Optional.of(
                new PgPayment(orderIdOf(same), "CANCELLED", 1_000, "KRW", 1_000, false)));
        assertThat(chargeService.refund(USER, same).status()).isEqualTo("REFUNDED");

        Long none = paidCharge(USER, 1_000);
        given(paymentGateway.findPayment(orderIdOf(none))).willReturn(Optional.of(
                new PgPayment(orderIdOf(none), "PAID", 1_000, "KRW", 0, false)));
        assertError(() -> chargeService.refund(USER, none), PointErrorCode.POINT_REFUND_REJECTED);
        assertThat(refundable(USER)).containsEntry(none, 1_000);

        // 1,000원 중 300P를 써서 700원을 환불하려는데, 관리자가 콘솔에서 1,000원을 먼저 전액 취소한 경우
        unlock(USER, 300);
        given(paymentGateway.findPayment(orderIdOf(none))).willReturn(Optional.of(
                new PgPayment(orderIdOf(none), "CANCELLED", 1_000, "KRW", 1_000, false)));
        assertError(() -> chargeService.refund(USER, none), PointErrorCode.POINT_PG_UNAVAILABLE);
        assertError(() -> chargeService.refund(USER, none), PointErrorCode.POINT_REFUND_NOT_ALLOWED);
    }

    @Test
    @DisplayName("환불: PG가 접수만 하면(REQUESTED) 환불 중으로 두고, 스케줄러가 1분 뒤 다시 조회해 마무리한다")
    void 접수만_된_환불() {
        Long chargeId = paidCharge(USER, 1_000);
        given(paymentGateway.cancelPayment(anyString(), anyInt(), anyInt(), anyString(), anyBoolean())).willReturn(false);

        PointsChargeRefundResponse requested = chargeService.refund(USER, chargeId);
        assertThat(requested.status()).isEqualTo("PAID");
        assertThat(requested.refundedAmount()).isEqualTo(1_000);

        String orderId = orderIdOf(chargeId);
        given(paymentGateway.findPayment(orderId)).willReturn(Optional.of(
                new PgPayment(orderId, "PAID", 1_000, "KRW", 0, true)));
        now = Instant.now().plus(Duration.ofMinutes(2));
        assertThat(chargeService.resolvePendingRefunds()).isZero();

        given(paymentGateway.findPayment(orderId)).willReturn(Optional.of(
                new PgPayment(orderId, "CANCELLED", 1_000, "KRW", 1_000, false)));
        assertThat(chargeService.resolvePendingRefunds()).isEqualTo(1);
        assertThat(chargeService.resolvePendingRefunds()).isZero();
    }

    @Test
    @DisplayName("소멸: 받은 지 1년이 지난 무료 포인트만 소멸하고(EXPIRE) 충전 포인트는 남는다")
    void 무료_포인트_소멸() {
        reward(USER, 500);
        paidCharge(USER, 1_000);
        now = START.plus(Duration.ofDays(364));
        assertThat(pointService.expireDuePoints()).isZero();

        now = START.plus(Duration.ofDays(365));
        assertThat(pointService.expireDuePoints()).isEqualTo(500);

        assertThat(pointService.getBalance(USER).balance()).isEqualTo(1_000);
        assertThat(histories(USER, PointHistoryFilter.USE)).singleElement()
                .satisfies(history -> {
                    assertThat(history.type()).isEqualTo("EXPIRE");
                    assertThat(history.amount()).isEqualTo(-500);
                    assertThat(history.balanceAfter()).isEqualTo(1_000);
                });
        assertThat(pointService.expireDuePoints()).isZero();
    }

    @Test
    @DisplayName("소멸: 스케줄러가 돌기 전이라도 만료된 무료 포인트로는 결제하지 않는다")
    void 만료된_포인트로_결제_안_함() {
        reward(USER, 100);
        now = START.plus(Duration.ofDays(366));

        assertError(() -> unlock(USER, 100), PointErrorCode.INSUFFICIENT_POINT_BALANCE);
        // 결제가 실패해 트랜잭션이 되돌려지므로 소멸도 같이 되돌려지고, 스케줄러가 다시 처리한다
        assertThat(pointService.expireDuePoints()).isEqualTo(100);
        assertThat(pointService.getBalance(USER).balance()).isZero();
    }

    @Test
    @DisplayName("기존 잔액 옮기기: 묶음이 없는 지갑은 내역을 다시 계산해 묶음을 만들고, 이미 옮긴 지갑은 건너뛴다")
    void 기존_잔액_옮기기() {
        reward(USER, 500);
        Long chargeId = paidCharge(USER, 1_000);
        unlock(USER, 300);
        // 묶음 테이블이 생기기 전 상태로 만든다
        jdbcTemplate.update("DELETE FROM point_lots");

        assertThat(pointService.migrateLegacyBalances()).isEqualTo(1);
        assertThat(pointService.migrateLegacyBalances()).isZero();

        assertThat(refundable(USER)).containsEntry(chargeId, 1_000);
        assertThat(jdbcTemplate.queryForObject(
                "select sum(remaining) from point_lots where user_id = ?", Integer.class, USER)).isEqualTo(1_200);
    }

    private void reward(Long userId, int amount) {
        pointService.rewardForReview(userId, ratingIds.incrementAndGet(), amount);
    }

    /** 결제를 확인해 PAID가 된 충전 id */
    private Long paidCharge(Long userId, int amount) {
        String orderId = chargeService.createCharge(userId, amount).orderId();
        given(paymentGateway.findPayment(orderId)).willReturn(Optional.of(new PgPayment(orderId, "PAID", amount, "KRW")));
        return chargeService.confirmCharge(userId, orderId).id();
    }

    /** 다른 회원의 추천 아이템을 열람해 amount를 쓴다(등록자 적립 없음) */
    private void unlock(Long userId, int amount) {
        pointService.payForUnlock(new UnlockPaymentCommand(userId, 99L, unlockIds.incrementAndGet(), amount, 0));
    }

    private String orderIdOf(Long chargeId) {
        return jdbcTemplate.queryForObject("select order_id from point_charges where id = ?", String.class, chargeId);
    }

    private java.util.Map<Long, Integer> refundable(Long userId) {
        return chargeService.getRefundableCharges(userId).stream()
                .collect(java.util.stream.Collectors.toMap(PointsChargesRefundableResponse::id,
                        PointsChargesRefundableResponse::refundableAmount));
    }

    private List<PointsResponse> histories(Long userId, PointHistoryFilter filter) {
        return pointService.getHistories(userId, filter, 0, 20).content();
    }

    private static void assertError(ThrowingCallable call, ErrorCode errorCode) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(errorCode);
    }
}
