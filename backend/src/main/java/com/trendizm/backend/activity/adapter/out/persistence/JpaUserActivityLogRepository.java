package com.trendizm.backend.activity.adapter.out.persistence;

import com.trendizm.backend.activity.application.port.out.UserActivityLogRepository;
import com.trendizm.backend.activity.domain.entity.UserActivityLog;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** UserActivityLogRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaUserActivityLogRepository extends JpaRepository<UserActivityLog, Long>, UserActivityLogRepository {

    /** 행을 하나씩 읽지 않고 한 번에 지운다 */
    @Override
    @Modifying(clearAutomatically = true)
    @Query("delete from UserActivityLog l where l.userId = :userId")
    int deleteAllOfUser(@Param("userId") Long userId);

    @Override
    @Modifying(clearAutomatically = true)
    @Query("delete from UserActivityLog l where l.createdAt < :before")
    int deleteCreatedBefore(@Param("before") LocalDateTime before);
}
