package com.trendizm.backend.chat.adapter.out.persistence;

import com.trendizm.backend.chat.application.port.out.ChatMessageSourceRepository;
import com.trendizm.backend.chat.domain.entity.ChatMessageSource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** ChatMessageSourceRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 out 포트만 알고 이 인터페이스는 모른다. */
public interface JpaChatMessageSourceRepository
        extends JpaRepository<ChatMessageSource, Long>, ChatMessageSourceRepository {

    /** 근거 테이블에는 대화 id가 없어서, 그 대화의 메시지 id로 골라 쿼리 하나로 지운다 */
    @Override
    @Modifying(flushAutomatically = true)
    @Query("""
            delete from ChatMessageSource s
            where s.messageId in (select m.id from ChatMessage m where m.conversationId = :conversationId)
            """)
    int deleteByConversationId(@Param("conversationId") Long conversationId);

    @Override
    @Modifying(flushAutomatically = true)
    @Query("""
            delete from ChatMessageSource s
            where s.messageId in (
                select m.id from ChatMessage m
                where m.conversationId in (select c.id from ChatConversation c where c.userId = :userId))
            """)
    int deleteByUserId(@Param("userId") Long userId);
}
