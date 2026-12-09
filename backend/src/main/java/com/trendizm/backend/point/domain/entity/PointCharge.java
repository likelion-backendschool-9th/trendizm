package com.trendizm.backend.point.domain.entity;

import com.trendizm.backend.global.entity.BaseTimeEntity;
import com.trendizm.backend.point.domain.enums.ChargeStatus;
import com.trendizm.backend.point.domain.enums.GrantStatus;
import com.trendizm.backend.point.domain.enums.PaymentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PostLoad;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;

/**
 * point_charges 테이블. PG(포트원) 충전 주문 하나가 행 하나다. 1원 = 1P.
 * orderId는 서버가 만들어 결제창에 paymentId로 넘기는 값이고, 포트원 결제 조회도 이 값으로 한다.
 * 상태는 PG 결제 상태(paymentStatus)와 포인트 지급 상태(grantStatus) 두 가지다. 바뀌는 곳:
 * - 주문 만들기: READY / PENDING
 * - 결제 확인, 금액이 같음: PAID / GRANTED (포인트 지급)
 * - 결제 확인, 금액이 다름: PAID / NOT_GRANTED (지급하지 않음. 관리자가 결제를 취소하면 CANCELLED / NOT_GRANTED)
 * - 지급 전에 결제가 취소됨: CANCELLED / NOT_GRANTED
 * - 환불을 마침: PARTIAL_CANCELLED(일부) 또는 CANCELLED(전액) / REFUNDED
 * 옛 status 칼럼은 두 상태로부터 계산해 함께 채운다(ChargeStatus 참고).
 * 바꿀 때는 서비스에서 행을 잠그고(findByOrderIdForUpdate) 바꿔서, 결제 확인 요청과 웹훅이 동시에 와도 포인트는 한 번만 지급된다.
 * 환불 중(PG 취소를 기다림)은 상태가 아니라 refundedAmount > 0이고 refundedAt이 null인 것으로 나타낸다.
 */
@Entity
@Table(name = "point_charges", indexes = @Index(columnList = "user_id, created_at"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PointCharge extends BaseTimeEntity {

    public static final int MAX_ORDER_ID_LENGTH = 64;
    /** 사용자가 직접 환불할 수 있는 기간(결제 확인 후). 전자상거래법의 청약철회 기간과 같다 */
    public static final Duration REFUND_PERIOD = Duration.ofDays(7);
    public static final int MAX_REFUND_REASON_LENGTH = 200;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    /** 서버가 만든 주문 번호 (포트원 paymentId) */
    @Column(nullable = false, unique = true, length = MAX_ORDER_ID_LENGTH)
    private String orderId;

    /** 결제 금액 = 충전 포인트. 결제를 확인할 때 포트원의 결제 금액과 대조한다 */
    @Column(nullable = false)
    private int amount;

    /** 옛 상태. 두 상태로부터 계산해 채운다(ChargeStatus 참고). 판단에는 쓰지 않는다 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ChargeStatus status;

    /**
     * PG 결제 상태. 지급 상태와 함께 바뀐다.
     * 이미 행이 있는 DB에도 칼럼을 추가할 수 있게(ddl-auto) 엔티티에서는 null을 허용한다. 운영은 SQL로 채운 뒤 NOT NULL로 바꾼다
     */
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private PaymentStatus paymentStatus;

    /** 포인트 지급 상태. null 허용 이유는 paymentStatus와 같다 */
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private GrantStatus grantStatus;

    /** 결제를 확인하고 포인트를 지급한 시각 */
    private LocalDateTime approvedAt;

    /**
     * 환불하는(했던) 금액. 0이면 환불하지 않았다.
     * PG 취소를 기다리는 동안에는 status가 PAID이고 refundedAt이 null이다(환불 중). PG 취소가 끝나면 REFUNDED가 된다.
     * 이미 있는 행에도 칼럼을 추가할 수 있게(ddl-auto) DB 기본값 0을 둔다
     */
    @ColumnDefault("0")
    @Column(nullable = false)
    private int refundedAmount;

    /** 환불을 마친 시각 */
    private LocalDateTime refundedAt;

    /** 관리자 환불·결제 취소 사유. 회원 본인 환불은 null */
    @Column(length = MAX_REFUND_REASON_LENGTH)
    private String refundReason;

    /** 환불·결제 취소를 한 관리자 회원 id. 회원 본인 환불은 null */
    private Long refundedBy;

    public static PointCharge create(Long userId, String orderId, int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("충전 금액은 0보다 커야 합니다. amount=" + amount);
        }
        PointCharge charge = new PointCharge();
        charge.userId = Objects.requireNonNull(userId, "userId");
        charge.orderId = Objects.requireNonNull(orderId, "orderId");
        charge.amount = amount;
        charge.changeStatus(PaymentStatus.READY, GrantStatus.PENDING);
        return charge;
    }

    /** 아직 결제를 확인하지 않았는지(지급 전) */
    public boolean isReady() {
        return grantStatus == GrantStatus.PENDING;
    }

    /** 결제는 됐는데 금액이 주문과 달라 포인트를 주지 않은 결제인지(관리자가 결제를 취소할 대상) */
    public boolean isMismatched() {
        return paymentStatus == PaymentStatus.PAID && grantStatus == GrantStatus.NOT_GRANTED;
    }

    /** 결제를 확인하고 포인트를 지급한다 */
    public void markPaid(LocalDateTime approvedAt) {
        requireReady();
        changeStatus(PaymentStatus.PAID, GrantStatus.GRANTED);
        this.approvedAt = Objects.requireNonNull(approvedAt, "approvedAt");
    }

    /** 결제는 됐지만 금액이 주문과 달라 지급하지 않는다 */
    public void markMismatched() {
        requireReady();
        changeStatus(PaymentStatus.PAID, GrantStatus.NOT_GRANTED);
    }

    /** 지급 전에 결제가 취소됐다 */
    public void markCancelled() {
        requireReady();
        changeStatus(PaymentStatus.CANCELLED, GrantStatus.NOT_GRANTED);
    }

    /** 환불 중이거나 환불했는지 */
    public boolean hasRefund() {
        return refundedAmount > 0;
    }

    /** 결제를 확인한 지 period가 지나지 않았는지(환불 기간). approvedAt이 없으면 false */
    public boolean isWithin(Duration period, LocalDateTime now) {
        return approvedAt != null && now.isBefore(approvedAt.plus(period));
    }

    /** PG 취소를 기다리는 중인지(환불·결제 취소를 시작했고 아직 마치지 않음) */
    public boolean isRefundPending() {
        return hasRefund() && refundedAt == null;
    }

    /**
     * 지급한 충전을 환불하려고 PG 취소를 요청하기 전에 환불할 금액을 잡아 둔다. 그사이 같은 충전을 또 환불하지 못한다.
     * 관리자 환불이면 처리자와 사유를, 회원 본인 환불이면 둘 다 null을 넘긴다
     */
    public void startRefund(int amount, Long refundedBy, String reason) {
        if (grantStatus != GrantStatus.GRANTED || hasRefund()) {
            throw new IllegalStateException("환불할 수 없는 충전입니다. " + describe());
        }
        if (amount <= 0 || amount > this.amount) {
            throw new IllegalArgumentException("환불 금액이 올바르지 않습니다. amount=" + amount);
        }
        this.refundedAmount = amount;
        this.refundedBy = refundedBy;
        this.refundReason = reason;
    }

    /**
     * 금액이 달라 지급하지 않은 결제(isMismatched)를 관리자가 취소하려고 PG 취소를 요청하기 전에 취소할 금액을 잡아 둔다.
     * 금액은 PG가 실제로 결제한 금액이라 주문 금액과 다를 수 있다. 포인트는 주지 않았으므로 건드리지 않는다
     */
    public void startVoid(int paidAmount, Long adminId, String reason) {
        if (!isMismatched() || hasRefund()) {
            throw new IllegalStateException("취소할 수 없는 결제입니다. " + describe());
        }
        if (paidAmount <= 0) {
            throw new IllegalArgumentException("취소 금액이 올바르지 않습니다. amount=" + paidAmount);
        }
        this.refundedAmount = paidAmount;
        this.refundedBy = Objects.requireNonNull(adminId, "adminId");
        this.refundReason = Objects.requireNonNull(reason, "reason");
    }

    /** PG 취소가 끝났다. 환불이면 남은 만큼 일부 취소(PARTIAL_CANCELLED)나 전액 취소, 금액 불일치 결제 취소면 전액 취소다 */
    public void completeRefund(LocalDateTime refundedAt) {
        if (!isRefundPending()) {
            throw new IllegalStateException("환불 중인 충전이 아닙니다. " + describe());
        }
        if (grantStatus == GrantStatus.GRANTED) {
            changeStatus(refundedAmount < amount ? PaymentStatus.PARTIAL_CANCELLED : PaymentStatus.CANCELLED,
                    GrantStatus.REFUNDED);
        } else {
            changeStatus(PaymentStatus.CANCELLED, GrantStatus.NOT_GRANTED);
        }
        this.refundedAt = Objects.requireNonNull(refundedAt, "refundedAt");
    }

    /** PG 취소가 실패해 환불·결제 취소를 되돌린다(다시 시도할 수 있게 처리자·사유도 지운다) */
    public void cancelRefund() {
        if (!isRefundPending()) {
            throw new IllegalStateException("환불 중인 충전이 아닙니다. " + describe());
        }
        this.refundedAmount = 0;
        this.refundedBy = null;
        this.refundReason = null;
    }

    /**
     * 두 상태가 비어 있거나 옛 상태와 맞지 않는 행은 옛 상태로 다시 채워 읽는다.
     * - 비어 있음: 칼럼을 추가하기 전에 만든 주문
     * - 맞지 않음: 두 상태를 채운 뒤 배포 전까지 돌던 옛 코드가 옛 상태만 바꾼 주문(예: 결제 확인으로 READY → PAID).
     *   이 코드는 changeStatus로 늘 셋을 함께 바꾸므로 맞지 않는 행은 옛 코드가 바꾼 것뿐이다
     * 운영은 배포 직후 SQL로 고치지만, 그 전에 읽혀도 판단이 틀리지 않게 한다. 쓰기 트랜잭션에서 읽히면 고친 값이 저장된다
     */
    @PostLoad
    void fillStatusesFromLegacy() {
        if (paymentStatus != null && grantStatus != null && legacyStatus(grantStatus) == status) {
            return;
        }
        switch (status) {
            case READY -> changeStatus(PaymentStatus.READY, GrantStatus.PENDING);
            case PAID -> changeStatus(PaymentStatus.PAID, GrantStatus.GRANTED);
            case FAILED -> changeStatus(PaymentStatus.CANCELLED, GrantStatus.NOT_GRANTED);
            case REFUNDED -> changeStatus(
                    refundedAmount < amount ? PaymentStatus.PARTIAL_CANCELLED : PaymentStatus.CANCELLED,
                    GrantStatus.REFUNDED);
        }
    }

    /** 두 상태를 바꾸고 옛 상태도 맞춘다. 상태는 여기서만 바꾼다 */
    private void changeStatus(PaymentStatus payment, GrantStatus grant) {
        this.paymentStatus = payment;
        this.grantStatus = grant;
        this.status = legacyStatus(grant);
    }

    /** 지급 상태에 맞는 옛 상태(ChargeStatus 참고) */
    static ChargeStatus legacyStatus(GrantStatus grant) {
        return switch (grant) {
            case PENDING -> ChargeStatus.READY;
            case GRANTED -> ChargeStatus.PAID;
            case NOT_GRANTED -> ChargeStatus.FAILED;
            case REFUNDED -> ChargeStatus.REFUNDED;
        };
    }

    private String describe() {
        return "orderId=" + orderId + ", payment=" + paymentStatus + ", grant=" + grantStatus
                + ", refundedAmount=" + refundedAmount;
    }

    private void requireReady() {
        if (!isReady()) {
            throw new IllegalStateException("이미 처리한 충전입니다. " + describe());
        }
    }
}
