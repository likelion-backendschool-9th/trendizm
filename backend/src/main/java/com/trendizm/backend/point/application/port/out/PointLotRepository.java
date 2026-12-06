package com.trendizm.backend.point.application.port.out;

import com.trendizm.backend.point.domain.entity.PointLot;
import com.trendizm.backend.point.domain.enums.PointLotKind;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;

/** 구현체는 adapter/out/persistence/JpaPointLotRepository (Spring Data가 자동 구현). 바꿀 때는 그 회원의 지갑을 먼저 잠근다 */
public interface PointLotRepository {

    PointLot save(PointLot lot);

    /** 남은 양이 있는 묶음 전부 (기존 잔액 옮기기에서 합을 낼 때만 쓴다) */
    List<PointLot> findByUserIdAndRemainingGreaterThanOrderByIdAsc(Long userId, int remaining);

    /** now까지 만료됐는데 남은 양이 있는 FREE 묶음. INDEX(user_id, kind, expires_at)로 찾고 보통 0건이다 */
    List<PointLot> findByUserIdAndKindAndExpiresAtLessThanEqualAndRemainingGreaterThan(
            Long userId, PointLotKind kind, LocalDateTime now, int remaining);

    /** 쓸 수 있는 FREE 묶음을 쓰는 순서(만료 빠른 순)로 pageable만큼 */
    List<PointLot> findByUserIdAndKindAndExpiresAtAfterAndRemainingGreaterThanOrderByExpiresAtAscIdAsc(
            Long userId, PointLotKind kind, LocalDateTime now, int remaining, Pageable pageable);

    /** PAID 묶음을 쓰는 순서(먼저 받은 순)로 pageable만큼 */
    List<PointLot> findByUserIdAndKindAndRemainingGreaterThanOrderByIdAsc(
            Long userId, PointLotKind kind, int remaining, Pageable pageable);

    /** 충전으로 받은 묶음. 환불 금액은 이 묶음의 remaining이다 */
    Optional<PointLot> findByChargeId(Long chargeId);

    /** 회원의 묶음이 하나라도 있는지(기존 잔액 옮기기에서 이미 옮긴 회원을 건너뛴다) */
    boolean existsByUserId(Long userId);

    /** now까지 만료됐는데 남은 양이 있는 무료 묶음의 회원 id (만료 스케줄러) */
    List<Long> findExpiredUserIds(LocalDateTime now);
}
