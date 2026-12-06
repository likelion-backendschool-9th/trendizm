package com.trendizm.backend.point.domain.entity;

import com.trendizm.backend.global.entity.BaseTimeEntity;
import com.trendizm.backend.point.domain.enums.ChargeStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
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
 * 상태는 READY에서 PAID나 FAILED로 한 번만 바뀐다. 바꿀 때는 서비스에서 행을 잠그고(findByOrderIdForUpdate) 바꿔서,
 * 결제 확인 요청과 웹훅이 동시에 와도 포인트는 한 번만 지급된다.
 */
@Entity
@Table(name = "point_charges", indexes = @Index(columnList = "user_id, created_at"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PointCharge extends BaseTimeEntity {

    public static final int MAX_ORDER_ID_LENGTH = 64;
    /** 사용자가 직접 환불할 수 있는 기간(결제 확인 후). 전자상거래법의 청약철회 기간과 같다 */
    public static final Duration REFUND_PERIOD = Duration.ofDays(7);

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

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ChargeStatus status;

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

    public static PointCharge create(Long userId, String orderId, int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("충전 금액은 0보다 커야 합니다. amount=" + amount);
        }
        PointCharge charge = new PointCharge();
        charge.userId = Objects.requireNonNull(userId, "userId");
        charge.orderId = Objects.requireNonNull(orderId, "orderId");
        charge.amount = amount;
        charge.status = ChargeStatus.READY;
        return charge;
    }

    public boolean isReady() {
        return status == ChargeStatus.READY;
    }

    public void markPaid(LocalDateTime approvedAt) {
        requireReady();
        this.status = ChargeStatus.PAID;
        this.approvedAt = Objects.requireNonNull(approvedAt, "approvedAt");
    }

    public void markFailed() {
        requireReady();
        this.status = ChargeStatus.FAILED;
    }

    /** 환불 중이거나 환불했는지 */
    public boolean hasRefund() {
        return refundedAmount > 0;
    }

    /** 결제를 확인한 지 period가 지나지 않았는지(환불 기간). approvedAt이 없으면 false */
    public boolean isWithin(Duration period, LocalDateTime now) {
        return approvedAt != null && now.isBefore(approvedAt.plus(period));
    }

    /** PG 취소를 요청하기 전에 환불할 금액을 잡아 둔다. 그사이 같은 충전을 또 환불하지 못한다 */
    public void startRefund(int amount) {
        if (status != ChargeStatus.PAID || hasRefund()) {
            throw new IllegalStateException("환불할 수 없는 충전입니다. orderId=" + orderId + ", status=" + status);
        }
        if (amount <= 0 || amount > this.amount) {
            throw new IllegalArgumentException("환불 금액이 올바르지 않습니다. amount=" + amount);
        }
        this.refundedAmount = amount;
    }

    /** PG 취소가 끝났다 */
    public void completeRefund(LocalDateTime refundedAt) {
        if (status != ChargeStatus.PAID || !hasRefund()) {
            throw new IllegalStateException("환불 중인 충전이 아닙니다. orderId=" + orderId + ", status=" + status);
        }
        this.status = ChargeStatus.REFUNDED;
        this.refundedAt = Objects.requireNonNull(refundedAt, "refundedAt");
    }

    /** PG 취소가 실패해 환불을 되돌린다 */
    public void cancelRefund() {
        if (status != ChargeStatus.PAID) {
            throw new IllegalStateException("환불 중인 충전이 아닙니다. orderId=" + orderId + ", status=" + status);
        }
        this.refundedAmount = 0;
    }

    private void requireReady() {
        if (!isReady()) {
            throw new IllegalStateException("이미 처리한 충전입니다. orderId=" + orderId + ", status=" + status);
        }
    }
}
