package com.trendizm.backend.point.application.port.out;

import com.trendizm.backend.point.domain.entity.PointCharge;
import com.trendizm.backend.point.domain.enums.GrantStatus;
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

    /** 환불 기간 안의 환불하지 않은 지급 완료 충전 (최근 것부터). 예: grantStatus=GRANTED, refundedAmount=0, approvedAt > 7일 전 */
    List<PointCharge> findByUserIdAndGrantStatusAndRefundedAmountAndApprovedAtAfterOrderByApprovedAtDesc(
            Long userId, GrantStatus grantStatus, int refundedAmount, LocalDateTime approvedAfter);

    /**
     * 환불 중(환불 금액 있음, 마친 시각 없음)이고 updatedBefore보다 먼저 시작한 충전 (환불 중 마무리 스케줄러).
     * 지급한 충전의 환불과 금액 불일치 결제의 관리자 취소를 함께 찾는다
     */
    List<PointCharge> findByRefundedAmountGreaterThanAndRefundedAtIsNullAndUpdatedAtBefore(
            int refundedAmount, LocalDateTime updatedBefore);
}
