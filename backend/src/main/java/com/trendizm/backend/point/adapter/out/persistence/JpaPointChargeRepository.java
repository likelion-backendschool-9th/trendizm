package com.trendizm.backend.point.adapter.out.persistence;

import com.trendizm.backend.point.application.port.out.PointChargeRepository;
import com.trendizm.backend.point.domain.entity.PointCharge;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** PointChargeRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaPointChargeRepository extends JpaRepository<PointCharge, Long>, PointChargeRepository {

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from PointCharge c where c.orderId = :orderId")
    Optional<PointCharge> findByOrderIdForUpdate(@Param("orderId") String orderId);

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from PointCharge c where c.id = :id")
    Optional<PointCharge> findByIdForUpdate(@Param("id") Long id);

    @Override
    @Query(value = """
            select c from PointCharge c
            where c.paymentStatus <> com.trendizm.backend.point.domain.enums.PaymentStatus.READY
              and (
                :filter = 'all'
                or (:filter = 'granted' and c.grantStatus = com.trendizm.backend.point.domain.enums.GrantStatus.GRANTED
                    and (c.refundedAmount = 0 or c.refundedAt is not null))
                or (:filter = 'refunding' and c.refundedAmount > 0 and c.refundedAt is null)
                or (:filter = 'refunded' and c.grantStatus = com.trendizm.backend.point.domain.enums.GrantStatus.REFUNDED)
                or (:filter = 'not_granted' and c.grantStatus = com.trendizm.backend.point.domain.enums.GrantStatus.NOT_GRANTED
                    and (c.refundedAmount = 0 or c.refundedAt is not null))
              )
              and (
                :keyword = ''
                or lower(c.orderId) like lower(concat('%', :#{escape(#keyword)}, '%')) escape :#{escapeCharacter()}
                or c.userId in :userIds
              )
            """,
            countQuery = """
            select count(c) from PointCharge c
            where c.paymentStatus <> com.trendizm.backend.point.domain.enums.PaymentStatus.READY
              and (
                :filter = 'all'
                or (:filter = 'granted' and c.grantStatus = com.trendizm.backend.point.domain.enums.GrantStatus.GRANTED
                    and (c.refundedAmount = 0 or c.refundedAt is not null))
                or (:filter = 'refunding' and c.refundedAmount > 0 and c.refundedAt is null)
                or (:filter = 'refunded' and c.grantStatus = com.trendizm.backend.point.domain.enums.GrantStatus.REFUNDED)
                or (:filter = 'not_granted' and c.grantStatus = com.trendizm.backend.point.domain.enums.GrantStatus.NOT_GRANTED
                    and (c.refundedAmount = 0 or c.refundedAt is not null))
              )
              and (
                :keyword = ''
                or lower(c.orderId) like lower(concat('%', :#{escape(#keyword)}, '%')) escape :#{escapeCharacter()}
                or c.userId in :userIds
              )
            """)
    Page<PointCharge> searchForAdmin(@Param("filter") String filter, @Param("keyword") String keyword,
                                     @Param("userIds") Collection<Long> userIds, Pageable pageable);

    @Override
    @Query("""
            select sum(c.amount) from PointCharge c
            where c.approvedAt >= :from and c.approvedAt < :to
            """)
    Long sumAmountApprovedBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Override
    @Query("""
            select sum(c.refundedAmount) from PointCharge c
            where c.refundedAt >= :from and c.refundedAt < :to
              and c.grantStatus = com.trendizm.backend.point.domain.enums.GrantStatus.REFUNDED
            """)
    Long sumRefundedBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Override
    @Query("""
            select count(c) from PointCharge c
            where c.refundedAmount > 0 and c.refundedAt is null
            """)
    long countRefunding();

    @Override
    @Query("""
            select count(c) from PointCharge c
            where c.paymentStatus = com.trendizm.backend.point.domain.enums.PaymentStatus.PAID
              and c.grantStatus = com.trendizm.backend.point.domain.enums.GrantStatus.NOT_GRANTED
              and (c.refundedAmount = 0 or c.refundedAt is not null)
            """)
    long countCancelRequired();
}
