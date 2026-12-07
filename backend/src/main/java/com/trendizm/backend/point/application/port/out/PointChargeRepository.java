package com.trendizm.backend.point.application.port.out;

import com.trendizm.backend.point.domain.entity.PointCharge;
import com.trendizm.backend.point.domain.enums.GrantStatus;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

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

    /**
     * 관리자 충전 목록. filter는 all·granted·refunding·refunded·not_granted.
     * READY(결제 대기)는 빼 둔다. granted는 환불 중을 빼고, not_granted도 환불 중(결제 취소 진행)을 빼서
     * 한 충전이 granted·refunding·refunded·not_granted 중 둘에 들어가지 않는다. all은 그 합이다.
     * keyword가 빈 글자가 아니면 주문번호 일부(대소문자 무시) 또는 userIds에 있는 회원의 충전이다.
     * userIds는 비우지 않는다(빈 IN은 쿼리가 깨진다). 해당하는 회원이 없으면 없는 id를 하나 넣는다.
     */
    Page<PointCharge> searchForAdmin(String filter, String keyword, Collection<Long> userIds, Pageable pageable);

    /** approvedAt이 [from, to)인 충전 금액 합. 결제 대기(approvedAt 없음)는 빠진다. 없으면 null */
    Long sumAmountApprovedBetween(LocalDateTime from, LocalDateTime to);

    /**
     * refundedAt이 [from, to)인 환불 금액 합. 지급한 포인트를 환불한 충전(REFUNDED)만 센다.
     * 금액 불일치 결제 취소는 충전 금액(approvedAt 기준)에 없으니 빼서 두 숫자의 기준을 맞춘다. 환불 중은 빠진다. 없으면 null
     */
    Long sumRefundedBetween(LocalDateTime from, LocalDateTime to);

    /** 환불 중(환불 금액이 있고 마친 시각이 없음) 건수 */
    long countRefunding();

    /**
     * 지급하지 않았고 아직 취소 중도 아닌 결제(PAID / NOT_GRANTED) 건수.
     * 이미 취소됐거나(CANCELLED) 취소 진행 중이면 세지 않는다
     */
    long countCancelRequired();
}
