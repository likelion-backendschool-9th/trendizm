package com.trendizm.backend.point.adapter.out.persistence;

import com.trendizm.backend.point.application.port.out.PointChargeRepository;
import com.trendizm.backend.point.domain.entity.PointCharge;
import jakarta.persistence.LockModeType;
import java.util.Optional;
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
}
