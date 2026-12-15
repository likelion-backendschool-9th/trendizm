package com.trendizm.backend.point.domain.entity;

import com.trendizm.backend.global.entity.BaseTimeEntity;
import com.trendizm.backend.point.domain.enums.PointLotKind;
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

/**
 * point_lots 테이블. 받은 포인트 한 묶음이 행 하나다.
 * 무료 포인트 유효기간(1년)과 일부 환불(그 충전에서 쓰고 남은 만큼)을 계산하려고 받은 건마다 남은 양을 따로 둔다.
 * 지갑 잔액은 이 회원 묶음의 remaining 합과 같다. 잔액이 바뀌는 트랜잭션에서 지갑을 잠근 뒤 함께 바꾼다.
 * 쓸 때는 FREE를 만료가 빠른 것부터, 그다음 PAID를 먼저 받은 것부터 뺀다(PointServiceImpl).
 */
@Entity
@Table(name = "point_lots", indexes = {
        @Index(columnList = "user_id, kind, expires_at"),
        @Index(columnList = "charge_id", unique = true),
        @Index(columnList = "expires_at, remaining")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PointLot extends BaseTimeEntity {

    /** 무료 포인트 유효기간 */
    public static final Duration FREE_VALIDITY = Duration.ofDays(365);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PointLotKind kind;

    /** 처음 받은 양 */
    @Column(nullable = false)
    private int amount;

    /** 남은 양 (0 ~ amount) */
    @Column(nullable = false)
    private int remaining;

    /** FREE만 받은 시각 + 1년. PAID는 null(기한 없음) */
    private LocalDateTime expiresAt;

    /** PAID일 때 어느 충전으로 받았는지. 충전 건당 묶음 하나 */
    private Long chargeId;

    private PointLot(Long userId, PointLotKind kind, int amount, LocalDateTime expiresAt, Long chargeId) {
        if (amount <= 0) {
            throw new IllegalArgumentException("포인트 묶음은 0보다 커야 합니다. amount=" + amount);
        }
        this.userId = Objects.requireNonNull(userId, "userId");
        this.kind = kind;
        this.amount = amount;
        this.remaining = amount;
        this.expiresAt = expiresAt;
        this.chargeId = chargeId;
    }

    /** PAID는 chargeId가, FREE는 expiresAt이 있어야 한다. 보통은 paid·free를 쓴다 */
    public static PointLot create(Long userId, PointLotKind kind, int amount, LocalDateTime expiresAt, Long chargeId) {
        if (kind == PointLotKind.PAID) {
            return new PointLot(userId, kind, amount, null, Objects.requireNonNull(chargeId, "chargeId"));
        }
        return new PointLot(userId, kind, amount, Objects.requireNonNull(expiresAt, "expiresAt"), null);
    }

    /** 충전으로 받은 포인트 */
    public static PointLot paid(Long userId, int amount, Long chargeId) {
        return create(userId, PointLotKind.PAID, amount, null, chargeId);
    }

    /** 무료 포인트. receivedAt + 1년에 만료된다 */
    public static PointLot free(Long userId, int amount, LocalDateTime receivedAt) {
        return create(userId, PointLotKind.FREE, amount, receivedAt.plus(FREE_VALIDITY), null);
    }

    public boolean isFree() {
        return kind == PointLotKind.FREE;
    }

    /** 무료 포인트가 now에 이미 만료됐는지. PAID는 항상 false */
    public boolean isExpired(LocalDateTime now) {
        return expiresAt != null && !expiresAt.isAfter(now);
    }

    /** 최대 amount만큼 빼고 실제로 뺀 양을 돌려준다 */
    public int use(int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("뺄 포인트는 0보다 커야 합니다. amount=" + amount);
        }
        int used = Math.min(amount, remaining);
        remaining -= used;
        return used;
    }

    /** 남은 양을 모두 빼고 그 양을 돌려준다 (소멸·환불) */
    public int takeAll() {
        int taken = remaining;
        remaining = 0;
        return taken;
    }

    /** 환불하지 못했을 때 takeAll로 뺀 양을 되돌린다 */
    public void restore(int amount) {
        if (amount <= 0 || remaining + amount > this.amount) {
            throw new IllegalArgumentException("되돌릴 수 없는 양입니다. remaining=" + remaining + ", amount=" + amount);
        }
        remaining += amount;
    }
}
