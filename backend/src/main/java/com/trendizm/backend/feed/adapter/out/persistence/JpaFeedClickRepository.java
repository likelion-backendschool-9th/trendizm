package com.trendizm.backend.feed.adapter.out.persistence;

import com.trendizm.backend.feed.application.port.out.FeedClickRepository;
import com.trendizm.backend.feed.domain.entity.FeedClick;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * FeedClickRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 FeedClickRepository만 안다.
 * 쿼리·잠금 설정은 out 포트에 JPA를 노출하지 않으려고 여기에 둔다.
 */
public interface JpaFeedClickRepository extends JpaRepository<FeedClick, UUID>, FeedClickRepository {

    @Override
    @Modifying
    @Query(value = """
            INSERT INTO feed_clicks (id, user_id, feed_id, last_clicked_at, click_count)
            VALUES (:id, :userId, :feedId, :lastClickedAt, :clickCount)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    // 충돌 대상을 적지 않는다: 테스트용 H2의 PostgreSQL 모드가 대상 없는 형태만 지원한다.
    // id는 새로 만든 UUID라 겹치지 않으므로, 걸리는 제약은 (user_id, feed_id)뿐이다
    int insertIfAbsent(@Param("id") UUID id, @Param("userId") Long userId, @Param("feedId") Long feedId,
                       @Param("lastClickedAt") LocalDateTime lastClickedAt, @Param("clickCount") int clickCount);

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from FeedClick c where c.userId = :userId and c.feedId in :feedIds order by c.feedId")
    List<FeedClick> findByUserIdAndFeedIdInForUpdate(@Param("userId") Long userId,
                                                     @Param("feedIds") Collection<Long> feedIds);

    @Override
    @Modifying(clearAutomatically = true)
    @Query("delete from FeedClick c where c.userId = :userId")
    int deleteAllOfUser(@Param("userId") Long userId);

    @Override
    @Modifying(clearAutomatically = true)
    @Query("delete from FeedClick c where c.lastClickedAt < :before")
    int deleteLastClickedBefore(@Param("before") LocalDateTime before);
}
