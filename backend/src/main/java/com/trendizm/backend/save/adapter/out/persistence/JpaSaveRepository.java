package com.trendizm.backend.save.adapter.out.persistence;

import com.trendizm.backend.save.application.port.out.SaveRepository;
import com.trendizm.backend.save.domain.entity.Save;
import com.trendizm.backend.save.domain.enums.SaveTargetContent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** SaveRepository(out 포트)의 메서드를 Spring Data가 구현한다 */
public interface JpaSaveRepository extends JpaRepository<Save, Long>, SaveRepository {

    /**
     * (user_id, target_content, target_id) 유니크 제약에 걸리면 넣지 않는다. 충돌 대상을 적지 않은 형태는 H2도 지원한다.
     * 네이티브 INSERT라 JPA Auditing이 동작하지 않아서 created_at을 직접 채운다.
     */
    @Override
    @Modifying
    @Query(value = """
            INSERT INTO saves (user_id, target_content, target_id, created_at)
            VALUES (:userId, :targetContent, :targetId, CURRENT_TIMESTAMP)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("userId") Long userId, @Param("targetContent") String targetContent,
                       @Param("targetId") Long targetId);

    @Override
    @Modifying
    @Query("""
            delete from Save s
            where s.userId = :userId and s.targetContent = :targetContent and s.targetId = :targetId
            """)
    int deleteByUserIdAndTargetContentAndTargetId(@Param("userId") Long userId,
                                                  @Param("targetContent") SaveTargetContent targetContent,
                                                  @Param("targetId") Long targetId);

    @Override
    @Modifying
    @Query("delete from Save s where s.userId = :userId")
    int deleteByUserId(@Param("userId") Long userId);
}
