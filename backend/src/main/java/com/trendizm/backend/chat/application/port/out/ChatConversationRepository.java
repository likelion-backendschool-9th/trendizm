package com.trendizm.backend.chat.application.port.out;

import com.trendizm.backend.chat.domain.entity.ChatConversation;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** 구현체는 adapter/out/persistence/JpaChatConversationRepository (Spring Data가 자동 구현) */
public interface ChatConversationRepository {

    ChatConversation save(ChatConversation conversation);

    /** 회원 본인의 대화. 없거나 남의 대화면 비어 있다 */
    Optional<ChatConversation> findByIdAndUserId(Long id, Long userId);

    /** 내 대화 목록. 마지막 메시지 시각 최신순, 같으면 id 역순 */
    Page<ChatConversation> findByUserIdOrderByLastMessageAtDescIdDesc(Long userId, Pageable pageable);

    void delete(ChatConversation conversation);
}
