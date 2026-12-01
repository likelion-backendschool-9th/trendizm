package com.trendizm.backend.chat.adapter.out.persistence;

import com.trendizm.backend.chat.application.port.out.ChatConversationRepository;
import com.trendizm.backend.chat.domain.entity.ChatConversation;
import org.springframework.data.jpa.repository.JpaRepository;

/** ChatConversationRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 out 포트만 알고 이 인터페이스는 모른다. */
public interface JpaChatConversationRepository
        extends JpaRepository<ChatConversation, Long>, ChatConversationRepository {
}
