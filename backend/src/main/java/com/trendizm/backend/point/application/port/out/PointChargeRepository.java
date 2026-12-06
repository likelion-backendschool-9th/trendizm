package com.trendizm.backend.point.application.port.out;

import com.trendizm.backend.point.domain.entity.PointCharge;
import com.trendizm.backend.point.domain.enums.ChargeStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** 구현체는 adapter/out/persistence/JpaPointChargeRepository (Spring Data가 자동 구현). */
public interface PointChargeRepository {

    PointCharge save(PointCharge charge);

    /** 잠그지 않고 읽는다 */
    Optional<PointCharge> findByOrderId(String orderId);

    /** 행을 잠그고 읽는다 (SELECT ... FOR UPDATE). 상태를 바꾸고 포인트를 지급할 때 쓴다 */
    Optional<PointCharge> findByOrderIdForUpdate(String orderId);

    /** 잠그지 않고 읽는다 */
    Optional<PointCharge> findById(Long id);

    /** 행을 잠그고 읽는다. 환불할 때 쓴다 */
    Optional<PointCharge> findByIdForUpdate(Long id);

    /** 환불 기간 안의 환불하지 않은 결제 완료 충전 (최근 것부터). 예: status=PAID, refundedAmount=0, approvedAt > 7일 전 */
    List<PointCharge> findByUserIdAndStatusAndRefundedAmountAndApprovedAtAfterOrderByApprovedAtDesc(
            Long userId, ChargeStatus status, int refundedAmount, LocalDateTime approvedAfter);

    /** 환불 중(PAID, 환불 금액 있음, 마친 시각 없음)이고 updatedBefore보다 먼저 환불을 시작한 충전 (환불 중 마무리 스케줄러) */
    List<PointCharge> findByStatusAndRefundedAmountGreaterThanAndRefundedAtIsNullAndUpdatedAtBefore(
            ChargeStatus status, int refundedAmount, LocalDateTime updatedBefore);
}
