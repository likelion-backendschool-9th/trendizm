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
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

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

    private void requireReady() {
        if (!isReady()) {
            throw new IllegalStateException("이미 처리한 충전입니다. orderId=" + orderId + ", status=" + status);
        }
    }
}
