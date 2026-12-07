package com.trendizm.backend.point.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.point.domain.enums.ChargeStatus;
import com.trendizm.backend.point.domain.enums.GrantStatus;
import com.trendizm.backend.point.domain.enums.PaymentStatus;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 충전의 결제 상태·지급 상태가 바뀌는 곳과, 함께 채우는 옛 상태 */
class PointChargeTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);

    private static PointCharge charge(int amount) {
        return PointCharge.create(1L, "point-test", amount);
    }

    private static void assertStatus(PointCharge charge, PaymentStatus payment, GrantStatus grant, ChargeStatus legacy) {
        assertThat(charge.getPaymentStatus()).isEqualTo(payment);
        assertThat(charge.getGrantStatus()).isEqualTo(grant);
        assertThat(charge.getStatus()).isEqualTo(legacy);
    }

    @Test
    @DisplayName("주문 READY / PENDING → 결제 확인 PAID / GRANTED")
    void 지급() {
        PointCharge charge = charge(1_000);
        assertStatus(charge, PaymentStatus.READY, GrantStatus.PENDING, ChargeStatus.READY);

        charge.markPaid(NOW);

        assertStatus(charge, PaymentStatus.PAID, GrantStatus.GRANTED, ChargeStatus.PAID);
    }

    @Test
    @DisplayName("금액 불일치는 PAID / NOT_GRANTED, 지급 전 취소는 CANCELLED / NOT_GRANTED. 옛 상태는 둘 다 FAILED")
    void 지급_안_함() {
        PointCharge mismatched = charge(1_000);
        mismatched.markMismatched();
        PointCharge cancelled = charge(1_000);
        cancelled.markCancelled();

        assertStatus(mismatched, PaymentStatus.PAID, GrantStatus.NOT_GRANTED, ChargeStatus.FAILED);
        assertThat(mismatched.isMismatched()).isTrue();
        assertStatus(cancelled, PaymentStatus.CANCELLED, GrantStatus.NOT_GRANTED, ChargeStatus.FAILED);
        assertThat(cancelled.isMismatched()).isFalse();
    }

    @Test
    @DisplayName("환불을 마치면 일부는 PARTIAL_CANCELLED, 전액은 CANCELLED / REFUNDED")
    void 환불() {
        PointCharge partial = charge(1_000);
        partial.markPaid(NOW);
        partial.startRefund(700, null, null);
        assertThat(partial.isRefundPending()).isTrue();
        assertStatus(partial, PaymentStatus.PAID, GrantStatus.GRANTED, ChargeStatus.PAID);
        partial.completeRefund(NOW);

        PointCharge full = charge(1_000);
        full.markPaid(NOW);
        full.startRefund(1_000, 9L, "회원 요청");
        full.completeRefund(NOW);

        assertStatus(partial, PaymentStatus.PARTIAL_CANCELLED, GrantStatus.REFUNDED, ChargeStatus.REFUNDED);
        assertStatus(full, PaymentStatus.CANCELLED, GrantStatus.REFUNDED, ChargeStatus.REFUNDED);
        assertThat(full.getRefundedBy()).isEqualTo(9L);
        assertThat(full.getRefundReason()).isEqualTo("회원 요청");
    }

    @Test
    @DisplayName("금액 불일치 결제 취소: PG 결제 금액(주문과 다를 수 있음)을 잡아 두고, 마치면 CANCELLED / NOT_GRANTED, 되돌리면 처리자·사유도 지운다")
    void 금액_불일치_취소() {
        PointCharge charge = charge(1_000);
        charge.markMismatched();

        charge.startVoid(500, 9L, "결제 금액 불일치");
        charge.cancelRefund();
        assertThat(charge.getRefundedAmount()).isZero();
        assertThat(charge.getRefundedBy()).isNull();
        assertThat(charge.getRefundReason()).isNull();

        charge.startVoid(500, 9L, "결제 금액 불일치");
        charge.completeRefund(NOW);
        assertStatus(charge, PaymentStatus.CANCELLED, GrantStatus.NOT_GRANTED, ChargeStatus.FAILED);
        assertThat(charge.getRefundedAmount()).isEqualTo(500);
        assertThat(charge.isMismatched()).isFalse();
    }

    @Test
    @DisplayName("순서가 틀리면 예외: 지급 전 환불, 지급한 충전을 결제 취소, 이미 처리한 주문을 다시 처리")
    void 잘못된_순서() {
        PointCharge ready = charge(1_000);
        assertThatThrownBy(() -> ready.startRefund(1_000, null, null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> ready.startVoid(1_000, 9L, "사유")).isInstanceOf(IllegalStateException.class);

        PointCharge paid = charge(1_000);
        paid.markPaid(NOW);
        assertThatThrownBy(() -> paid.startVoid(1_000, 9L, "사유")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(paid::markCancelled).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(paid::cancelRefund).isInstanceOf(IllegalStateException.class);

        PointCharge cancelled = charge(1_000);
        cancelled.markCancelled();
        assertThatThrownBy(() -> cancelled.startVoid(1_000, 9L, "사유")).isInstanceOf(IllegalStateException.class);
    }
}
