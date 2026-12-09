package com.trendizm.backend.point.adapter.out.persistence;

import com.trendizm.backend.point.application.port.out.PointLotRepository;
import com.trendizm.backend.point.domain.entity.PointLot;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** PointLotRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaPointLotRepository extends JpaRepository<PointLot, Long>, PointLotRepository {

    /** INDEX(expires_at, remaining)로 찾는다. PAID는 expires_at이 null이라 걸리지 않는다 */
    @Override
    @Query("""
            select distinct l.userId from PointLot l
            where l.expiresAt <= :now and l.remaining > 0
            """)
    List<Long> findExpiredUserIds(@Param("now") LocalDateTime now);
}
