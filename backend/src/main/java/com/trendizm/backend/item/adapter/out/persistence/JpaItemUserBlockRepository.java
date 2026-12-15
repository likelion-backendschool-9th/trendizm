package com.trendizm.backend.item.adapter.out.persistence;

import com.trendizm.backend.item.application.port.out.ItemUserBlockRepository;
import com.trendizm.backend.item.domain.entity.ItemUserBlock;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** ItemUserBlockRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaItemUserBlockRepository extends JpaRepository<ItemUserBlock, Long>, ItemUserBlockRepository {

    /**
     * (blocker_id, blocked_id) 유니크 제약에 걸리면 넣지 않는다. 충돌 대상을 적지 않은 형태는 H2도 지원한다.
     * 네이티브 INSERT라 JPA Auditing이 동작하지 않아서 created_at을 직접 채운다.
     */
    @Override
    @Modifying
    @Query(value = """
            INSERT INTO item_user_blocks (blocker_id, blocked_id, created_at)
            VALUES (:blockerId, :blockedId, CURRENT_TIMESTAMP)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("blockerId") Long blockerId, @Param("blockedId") Long blockedId);

    @Override
    @Query("select b.blockedId from ItemUserBlock b where b.blockerId = :blockerId")
    List<Long> findBlockedIds(@Param("blockerId") Long blockerId);

    @Override
    @Modifying
    @Query("delete from ItemUserBlock b where b.id = :id and b.blockerId = :blockerId")
    int deleteByIdAndBlockerId(@Param("id") Long id, @Param("blockerId") Long blockerId);

    @Override
    @Modifying
    @Query("delete from ItemUserBlock b where b.blockerId = :blockerId")
    int deleteByBlockerId(@Param("blockerId") Long blockerId);
}
