package com.trendizm.backend.point.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.point.application.dto.PointsChargeRefundResponse;
import com.trendizm.backend.point.application.dto.PointsChargesConfirmResponse;
import com.trendizm.backend.point.application.dto.PointsChargesResponse;
import com.trendizm.backend.point.application.exception.PointErrorCode;
import com.trendizm.backend.point.application.port.PointChargeService;
import com.trendizm.backend.point.application.port.PointService;
import com.trendizm.backend.point.application.port.out.external.PaymentGateway;
import com.trendizm.backend.point.application.port.out.external.PgPayment;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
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
 * 충전의 결제 상태(paymentStatus)·지급 상태(grantStatus), 관리자 환불의 사유·처리자, 금액 불일치 결제의 관리자 취소.
 * 환불은 트랜잭션 밖에서 단계별로 커밋하므로 @Transactional을 붙이지 않고, 테스트가 끝나면 테이블을 비운다.
 */
@SpringBootTest
@Sql(statements = {"DELETE FROM point_lots", "DELETE FROM point_histories", "DELETE FROM point_wallets",
        "DELETE FROM point_charges"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
@DisplayName("충전 결제 상태와 지급 상태")
class PointPaymentStatusTest {

    private static final Long USER = 1L;
    private static final Long ADMIN = 900L;
    private static final Instant START = Instant.parse("2026-12-08T01:00:00Z");
    private static final String VOID_REASON = "관리자 결제 취소(결제 금액 불일치)";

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

    @BeforeEach
    void setUp() {
        given(paymentGateway.isConfigured()).willReturn(true);
        given(clock.instant()).willAnswer(invocation -> now);
        given(clock.getZone()).willReturn(ZoneOffset.UTC);
        given(paymentGateway.cancelPayment(anyString(), anyInt(), anyInt(), anyString(), anyBoolean())).willReturn(true);
    }

    @Test
    @DisplayName("주문은 READY / PENDING, 금액이 같은 결제는 PAID / GRANTED. 화면용 옛 status도 같이 바뀐다")
    void 지급() {
        PointsChargesResponse created = chargeService.createCharge(USER, 1_000);
        assertThat(created).extracting(PointsChargesResponse::status, PointsChargesResponse::paymentStatus,
                PointsChargesResponse::grantStatus).containsExactly("READY", "READY", "PENDING");

        PointsChargesConfirmResponse paid = confirm(created.orderId(), new PgPayment(created.orderId(), "PAID", 1_000, "KRW"));

        assertThat(paid).extracting(PointsChargesConfirmResponse::status, PointsChargesConfirmResponse::paymentStatus,
                PointsChargesConfirmResponse::grantStatus).containsExactly("PAID", "PAID", "GRANTED");
    }

    @Test
    @DisplayName("금액이 다른 결제는 PAID / NOT_GRANTED, 지급 전 취소는 CANCELLED / NOT_GRANTED로 구별한다. 회원에게는 둘 다 실패")
    void 금액_불일치와_취소_구별() {
        String mismatched = mismatchedCharge(1_000, 500);
        String cancelled = chargeService.createCharge(USER, 1_000).orderId();
        given(paymentGateway.findPayment(cancelled))
                .willReturn(Optional.of(new PgPayment(cancelled, "CANCELLED", 1_000, "KRW")));
        assertError(() -> chargeService.confirmCharge(USER, cancelled), PointErrorCode.POINT_CHARGE_FAILED);

        assertThat(row(mismatched)).containsEntry("STATUS", "FAILED")
                .containsEntry("PAYMENT_STATUS", "PAID").containsEntry("GRANT_STATUS", "NOT_GRANTED");
        assertThat(row(cancelled)).containsEntry("STATUS", "FAILED")
                .containsEntry("PAYMENT_STATUS", "CANCELLED").containsEntry("GRANT_STATUS", "NOT_GRANTED");
        assertThat(pointService.getBalance(USER).balance()).isZero();
    }

    @Test
    @DisplayName("회원 환불: 일부면 PARTIAL_CANCELLED, 전액이면 CANCELLED / REFUNDED. 처리자·사유는 비운다")
    void 회원_환불_상태() {
        Long partial = paidCharge(1_000);
        pointService.payForUnlock(new com.trendizm.backend.point.application.dto.command.UnlockPaymentCommand(
                USER, 99L, 1L, 300, 0));
        Long full = paidCharge(2_000);

        assertThat(chargeService.refund(USER, partial)).extracting(PointsChargeRefundResponse::paymentStatus,
                PointsChargeRefundResponse::grantStatus).containsExactly("PARTIAL_CANCELLED", "REFUNDED");
        assertThat(chargeService.refund(USER, full)).extracting(PointsChargeRefundResponse::status,
                PointsChargeRefundResponse::paymentStatus, PointsChargeRefundResponse::grantStatus)
                .containsExactly("REFUNDED", "CANCELLED", "REFUNDED");
        assertThat(row(full)).containsEntry("REFUNDED_BY", null).containsEntry("REFUND_REASON", null);
    }

    @Test
    @DisplayName("관리자 환불: 처리한 관리자와 사유를 남긴다")
    void 관리자_환불_사유() {
        Long chargeId = paidCharge(1_000);

        PointsChargesResponse refunded = chargeService.refundByAdmin(chargeId, ADMIN, "중복 결제 문의");

        assertThat(refunded.grantStatus()).isEqualTo("REFUNDED");
        assertThat(row(chargeId)).containsEntry("REFUNDED_BY", ADMIN).containsEntry("REFUND_REASON", "중복 결제 문의");
    }

    @Test
    @DisplayName("관리자 환불 사유가 없거나, 보이는 글자가 없거나, 200자를 넘거나, 제어 문자가 있으면 400이고 아무것도 바꾸지 않는다")
    void 관리자_환불_사유_검사() {
        Long chargeId = paidCharge(1_000);

        for (String reason : new String[] {null, "", "  ", "​", "가".repeat(201), "사유\u0000"}) {
            assertError(() -> chargeService.refundByAdmin(chargeId, ADMIN, reason),
                    PointErrorCode.POINT_REFUND_REASON_INVALID);
        }

        verify(paymentGateway, never()).cancelPayment(anyString(), anyInt(), anyInt(), anyString(), anyBoolean());
        assertThat(pointService.getBalance(USER).balance()).isEqualTo(1_000);
        assertThat(chargeService.refundByAdmin(chargeId, ADMIN, "가".repeat(200)).grantStatus()).isEqualTo("REFUNDED");
    }

    @Test
    @DisplayName("금액 불일치 결제는 관리자가 PG 결제 금액 전체를 취소한다. 포인트·내역은 그대로고 CANCELLED / NOT_GRANTED")
    void 금액_불일치_결제_취소() {
        String orderId = mismatchedCharge(1_000, 500);
        Long chargeId = idOf(orderId);
        given(paymentGateway.findPayment(orderId)).willReturn(Optional.of(new PgPayment(orderId, "PAID", 500, "KRW")));

        PointsChargesResponse voided = chargeService.refundByAdmin(chargeId, ADMIN, "결제창 금액 변조 의심");

        verify(paymentGateway).cancelPayment(orderId, 500, 500, VOID_REASON, true);
        assertThat(voided).extracting(PointsChargesResponse::status, PointsChargesResponse::paymentStatus,
                PointsChargesResponse::grantStatus, PointsChargesResponse::refundedAmount)
                .containsExactly("FAILED", "CANCELLED", "NOT_GRANTED", 500);
        assertThat(voided.refundedAt()).isNotNull();
        assertThat(row(chargeId)).containsEntry("REFUNDED_BY", ADMIN).containsEntry("REFUND_REASON", "결제창 금액 변조 의심");
        assertThat(pointService.getBalance(USER).balance()).isZero();
        assertThat(jdbcTemplate.queryForObject("select count(*) from point_histories", Integer.class)).isZero();
        assertError(() -> chargeService.refundByAdmin(chargeId, ADMIN, "다시"), PointErrorCode.POINT_REFUND_NOT_ALLOWED);
    }

    @Test
    @DisplayName("포트원 콘솔에서 이미 전액 취소한 금액 불일치 결제는 PG를 부르지 않고 CANCELLED / NOT_GRANTED로 닫는다")
    void 콘솔에서_취소한_금액_불일치_결제() {
        String orderId = mismatchedCharge(1_000, 500);
        Long chargeId = idOf(orderId);
        given(paymentGateway.findPayment(orderId))
                .willReturn(Optional.of(new PgPayment(orderId, "CANCELLED", 500, "KRW", 500, false)));

        PointsChargesResponse closed = chargeService.refundByAdmin(chargeId, ADMIN, "콘솔에서 먼저 취소함");

        verify(paymentGateway, never()).cancelPayment(anyString(), anyInt(), anyInt(), anyString(), anyBoolean());
        assertThat(closed).extracting(PointsChargesResponse::paymentStatus, PointsChargesResponse::grantStatus,
                PointsChargesResponse::refundedAmount).containsExactly("CANCELLED", "NOT_GRANTED", 500);
        assertThat(closed.refundedAt()).isNotNull();
        assertThat(row(chargeId)).containsEntry("REFUNDED_BY", ADMIN).containsEntry("REFUND_REASON", "콘솔에서 먼저 취소함");
        assertError(() -> chargeService.refundByAdmin(chargeId, ADMIN, "다시"), PointErrorCode.POINT_REFUND_NOT_ALLOWED);
    }

    @Test
    @DisplayName("금액 불일치 결제는 회원이 환불할 수 없고, 지급 전 취소된 결제는 관리자도 환불할 수 없다")
    void 환불할_수_없는_결제() {
        Long mismatched = idOf(mismatchedCharge(1_000, 500));
        String cancelledOrder = chargeService.createCharge(USER, 1_000).orderId();
        given(paymentGateway.findPayment(cancelledOrder))
                .willReturn(Optional.of(new PgPayment(cancelledOrder, "CANCELLED", 1_000, "KRW")));
        assertError(() -> chargeService.confirmCharge(USER, cancelledOrder), PointErrorCode.POINT_CHARGE_FAILED);

        assertError(() -> chargeService.refund(USER, mismatched), PointErrorCode.POINT_REFUND_NOT_ALLOWED);
        assertError(() -> chargeService.refundByAdmin(idOf(cancelledOrder), ADMIN, "사유"),
                PointErrorCode.POINT_REFUND_NOT_ALLOWED);
    }

    @Test
    @DisplayName("금액 불일치 결제 취소: PG에서 이미 일부 취소된 결제는 취소 금액을 맞출 수 없어 거절한다")
    void 금액_불일치_이미_일부_취소() {
        String orderId = mismatchedCharge(1_000, 500);
        given(paymentGateway.findPayment(orderId))
                .willReturn(Optional.of(new PgPayment(orderId, "PARTIAL_CANCELLED", 500, "KRW", 100, false)));

        assertError(() -> chargeService.refundByAdmin(idOf(orderId), ADMIN, "사유"),
                PointErrorCode.POINT_REFUND_NOT_ALLOWED);
        verify(paymentGateway, never()).cancelPayment(anyString(), anyInt(), anyInt(), anyString(), anyBoolean());
    }

    @Test
    @DisplayName("금액 불일치 결제 취소: PG가 거절하면 취소 전으로 되돌려(처리자·사유도 지움) 다시 시도할 수 있다")
    void 금액_불일치_취소_거절() {
        String orderId = mismatchedCharge(1_000, 500);
        Long chargeId = idOf(orderId);
        given(paymentGateway.findPayment(orderId)).willReturn(Optional.of(new PgPayment(orderId, "PAID", 500, "KRW")));
        willThrow(new BusinessException(PointErrorCode.POINT_REFUND_REJECTED))
                .given(paymentGateway).cancelPayment(anyString(), anyInt(), anyInt(), anyString(), anyBoolean());

        assertError(() -> chargeService.refundByAdmin(chargeId, ADMIN, "사유"), PointErrorCode.POINT_REFUND_REJECTED);

        assertThat(row(chargeId)).containsEntry("PAYMENT_STATUS", "PAID").containsEntry("GRANT_STATUS", "NOT_GRANTED")
                .containsEntry("REFUNDED_AMOUNT", 0).containsEntry("REFUNDED_BY", null)
                .containsEntry("REFUND_REASON", null);
        assertThat(jdbcTemplate.queryForObject("select count(*) from point_histories", Integer.class)).isZero();
    }

    @Test
    @DisplayName("금액 불일치 결제 취소: PG가 접수만 하면 취소 중으로 두고, 스케줄러가 다시 조회해 마무리한다")
    void 금액_불일치_취소_접수만() {
        String orderId = mismatchedCharge(1_000, 500);
        Long chargeId = idOf(orderId);
        given(paymentGateway.findPayment(orderId)).willReturn(Optional.of(new PgPayment(orderId, "PAID", 500, "KRW")));
        given(paymentGateway.cancelPayment(anyString(), anyInt(), anyInt(), anyString(), anyBoolean())).willReturn(false);

        PointsChargesResponse requested = chargeService.refundByAdmin(chargeId, ADMIN, "사유");
        assertThat(requested).extracting(PointsChargesResponse::paymentStatus, PointsChargesResponse::refundedAmount)
                .containsExactly("PAID", 500);
        assertThat(requested.refundedAt()).isNull();

        given(paymentGateway.findPayment(orderId))
                .willReturn(Optional.of(new PgPayment(orderId, "CANCELLED", 500, "KRW", 500, false)));
        now = Instant.now().plus(Duration.ofMinutes(2));
        assertThat(chargeService.resolvePendingRefunds()).isEqualTo(1);

        assertThat(row(chargeId)).containsEntry("PAYMENT_STATUS", "CANCELLED").containsEntry("GRANT_STATUS", "NOT_GRANTED");
        assertThat(pointService.getBalance(USER).balance()).isZero();
    }

    @Test
    @DisplayName("금액 불일치 결제 취소: 취소 중인데 PG에 취소된 것이 없으면 포인트 없이 취소 전으로만 되돌린다")
    void 금액_불일치_취소_중_취소_없음() {
        String orderId = mismatchedCharge(1_000, 500);
        Long chargeId = idOf(orderId);
        given(paymentGateway.findPayment(orderId)).willReturn(Optional.of(new PgPayment(orderId, "PAID", 500, "KRW")));
        willThrow(new BusinessException(PointErrorCode.POINT_PG_UNAVAILABLE))
                .given(paymentGateway).cancelPayment(anyString(), anyInt(), anyInt(), anyString(), anyBoolean());
        assertError(() -> chargeService.refundByAdmin(chargeId, ADMIN, "사유"), PointErrorCode.POINT_PG_UNAVAILABLE);

        PointsChargesResponse resolved = chargeService.resolvePendingRefund(chargeId);

        assertThat(resolved).extracting(PointsChargesResponse::paymentStatus, PointsChargesResponse::grantStatus,
                PointsChargesResponse::refundedAmount).containsExactly("PAID", "NOT_GRANTED", 0);
        assertThat(pointService.getBalance(USER).balance()).isZero();
        assertThat(jdbcTemplate.queryForObject("select count(*) from point_histories", Integer.class)).isZero();
    }

    @Test
    @DisplayName("두 상태 칼럼이 비어 있는 옛 주문은 옛 status로 채워 읽는다(운영 SQL을 돌리기 전에 읽혀도 판단이 맞다)")
    void 옛_주문_읽기() {
        insertLegacy("legacy-paid", "PAID", 1_000, 0);
        insertLegacy("legacy-partial", "REFUNDED", 1_000, 700);
        insertLegacy("legacy-full", "REFUNDED", 1_000, 1_000);
        insertLegacy("legacy-failed", "FAILED", 1_000, 0);

        assertThat(chargeService.confirmCharge(USER, "legacy-paid")).extracting(PointsChargesConfirmResponse::paymentStatus,
                PointsChargesConfirmResponse::grantStatus).containsExactly("PAID", "GRANTED");
        assertThat(chargeService.confirmCharge(USER, "legacy-partial")).extracting(PointsChargesConfirmResponse::paymentStatus,
                PointsChargesConfirmResponse::grantStatus).containsExactly("PARTIAL_CANCELLED", "REFUNDED");
        assertThat(chargeService.confirmCharge(USER, "legacy-full").paymentStatus()).isEqualTo("CANCELLED");
        assertError(() -> chargeService.confirmCharge(USER, "legacy-failed"), PointErrorCode.POINT_CHARGE_FAILED);
    }

    @Test
    @DisplayName("두 상태를 채운 뒤 옛 코드가 옛 status만 바꾼 행은 옛 status로 다시 채워 읽는다(배포 전 결제 확인·환불)")
    void 옛_코드가_바꾼_주문_읽기() {
        // 1차 SQL 뒤 배포 전까지 옛 코드가 결제 확인(READY → PAID)과 일부 환불 완료(PAID → REFUNDED)를 한 경우
        insertLegacy("drift-paid", "PAID", 1_000, 0);
        jdbcTemplate.update("update point_charges set payment_status = 'READY', grant_status = 'PENDING' where order_id = ?",
                "drift-paid");
        insertLegacy("drift-refunded", "REFUNDED", 1_000, 700);
        jdbcTemplate.update("update point_charges set payment_status = 'PAID', grant_status = 'GRANTED' where order_id = ?",
                "drift-refunded");

        assertThat(chargeService.confirmCharge(USER, "drift-paid")).extracting(PointsChargesConfirmResponse::paymentStatus,
                PointsChargesConfirmResponse::grantStatus).containsExactly("PAID", "GRANTED");
        assertThat(chargeService.confirmCharge(USER, "drift-refunded")).extracting(PointsChargesConfirmResponse::paymentStatus,
                PointsChargesConfirmResponse::grantStatus).containsExactly("PARTIAL_CANCELLED", "REFUNDED");
    }

    /** 결제를 확인해 PAID / GRANTED가 된 충전 id */
    private Long paidCharge(int amount) {
        String orderId = chargeService.createCharge(USER, amount).orderId();
        return confirm(orderId, new PgPayment(orderId, "PAID", amount, "KRW")).id();
    }

    /** 주문 금액(amount)과 다르게(paid) 결제돼 지급하지 않은 주문 번호 */
    private String mismatchedCharge(int amount, int paid) {
        String orderId = chargeService.createCharge(USER, amount).orderId();
        given(paymentGateway.findPayment(orderId)).willReturn(Optional.of(new PgPayment(orderId, "PAID", paid, "KRW")));
        assertError(() -> chargeService.confirmCharge(USER, orderId), PointErrorCode.POINT_CHARGE_FAILED);
        return orderId;
    }

    private PointsChargesConfirmResponse confirm(String orderId, PgPayment payment) {
        given(paymentGateway.findPayment(orderId)).willReturn(Optional.of(payment));
        return chargeService.confirmCharge(USER, orderId);
    }

    private Long idOf(String orderId) {
        return jdbcTemplate.queryForObject("select id from point_charges where order_id = ?", Long.class, orderId);
    }

    private Map<String, Object> row(String orderId) {
        return row(idOf(orderId));
    }

    private Map<String, Object> row(Long chargeId) {
        return jdbcTemplate.queryForMap("""
                select status, payment_status, grant_status, refunded_amount, refunded_by, refund_reason
                from point_charges where id = ?""", chargeId);
    }

    /** 두 상태 칼럼을 추가하기 전에 만든 주문(칼럼이 비어 있음) */
    private void insertLegacy(String orderId, String status, int amount, int refundedAmount) {
        jdbcTemplate.update("""
                insert into point_charges (created_at, updated_at, user_id, order_id, amount, status, approved_at,
                                           refunded_amount, refunded_at)
                values (current_timestamp, current_timestamp, ?, ?, ?, ?, current_timestamp, ?,
                        case when ? > 0 then current_timestamp end)""",
                USER, orderId, amount, status, refundedAmount, refundedAmount);
    }

    private static void assertError(ThrowingCallable call, ErrorCode errorCode) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(errorCode);
    }
}
