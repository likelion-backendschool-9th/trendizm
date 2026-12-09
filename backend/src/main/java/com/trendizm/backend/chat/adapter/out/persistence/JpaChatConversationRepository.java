package com.trendizm.backend.chat.adapter.out.persistence;

import com.trendizm.backend.chat.application.port.out.ChatConversationRepository;
import com.trendizm.backend.chat.domain.entity.ChatConversation;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** ChatConversationRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 out 포트만 알고 이 인터페이스는 모른다. */
public interface JpaChatConversationRepository
        extends JpaRepository<ChatConversation, Long>, ChatConversationRepository {

    @Override
    @Modifying(flushAutomatically = true)
    @Query("update ChatConversation c set c.lastMessageAt = :lastMessageAt where c.id = :id and c.userId = :userId")
    int touch(@Param("id") Long id, @Param("userId") Long userId, @Param("lastMessageAt") LocalDateTime lastMessageAt);

    /** 메서드 이름 삭제(deleteBy...)는 행을 읽어서 지우므로, 동시 삭제에도 안전하게 쿼리 하나로 지운다 */
    @Override
    @Modifying(flushAutomatically = true)
    @Query("delete from ChatConversation c where c.id = :id and c.userId = :userId")
    int deleteByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);

    @Override
    @Modifying(flushAutomatically = true)
    @Query("delete from ChatConversation c where c.userId = :userId")
    int deleteByUserId(@Param("userId") Long userId);
}
