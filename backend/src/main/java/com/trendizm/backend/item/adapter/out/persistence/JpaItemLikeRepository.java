package com.trendizm.backend.item.adapter.out.persistence;

import com.trendizm.backend.item.application.port.out.ItemLikeRepository;
import com.trendizm.backend.item.application.port.out.external.CountByKey;
import com.trendizm.backend.item.domain.entity.ItemLike;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** ItemLikeRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaItemLikeRepository extends JpaRepository<ItemLike, Long>, ItemLikeRepository {

    /**
     * (item_id, user_id) 유니크 제약에 걸리면 넣지 않는다. 충돌 대상을 적지 않은 형태는 H2도 지원한다.
     * 네이티브 INSERT라 JPA Auditing이 동작하지 않아서 created_at을 직접 채운다.
     */
    @Override
    @Modifying
    @Query(value = """
            INSERT INTO item_likes (item_id, user_id, created_at)
            VALUES (:itemId, :userId, CURRENT_TIMESTAMP)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("itemId") Long itemId, @Param("userId") Long userId);

    @Override
    @Modifying
    @Query("delete from ItemLike l where l.itemId = :itemId and l.userId = :userId")
    int deleteByItemIdAndUserId(@Param("itemId") Long itemId, @Param("userId") Long userId);

    @Override
    @Query("""
            select new com.trendizm.backend.item.application.port.out.external.CountByKey(l.itemId, count(l))
            from ItemLike l
            where l.itemId in :itemIds
            group by l.itemId
            """)
    List<CountByKey> countGroupByItemId(@Param("itemIds") Collection<Long> itemIds);

    @Override
    @Query("select l.itemId from ItemLike l where l.userId = :userId and l.itemId in :itemIds")
    List<Long> findLikedItemIds(@Param("userId") Long userId, @Param("itemIds") Collection<Long> itemIds);
}
