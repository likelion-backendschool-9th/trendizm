package com.trendizm.backend.chat.adapter.out.persistence;

import com.trendizm.backend.chat.application.port.out.ChatMessageRepository;
import com.trendizm.backend.chat.domain.entity.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** ChatMessageRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 out 포트만 알고 이 인터페이스는 모른다. */
public interface JpaChatMessageRepository extends JpaRepository<ChatMessage, Long>, ChatMessageRepository {

    /**
     * 메서드 이름 삭제(deleteBy...)는 행을 하나씩 읽어 지우므로 쿼리 하나로 지운다.
     * 영속성 컨텍스트는 비우지 않는다. 비우면 서비스가 읽어 둔 대화 엔티티까지 분리되어 삭제할 때 조회가 한 번 더 나간다
     */
    @Override
    @Modifying(flushAutomatically = true)
    @Query("delete from ChatMessage m where m.conversationId = :conversationId")
    int deleteByConversationId(@Param("conversationId") Long conversationId);

    @Override
    @Modifying(flushAutomatically = true)
    @Query("""
            delete from ChatMessage m
            where m.conversationId in (select c.id from ChatConversation c where c.userId = :userId)
            """)
    int deleteByUserId(@Param("userId") Long userId);
}
