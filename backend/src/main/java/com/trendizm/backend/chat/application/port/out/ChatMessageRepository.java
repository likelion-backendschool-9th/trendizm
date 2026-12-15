package com.trendizm.backend.chat.application.port.out;

import com.trendizm.backend.chat.domain.entity.ChatMessage;
import java.util.List;
import org.springframework.data.domain.Pageable;

/** 구현체는 adapter/out/persistence/JpaChatMessageRepository (Spring Data가 자동 구현) */
public interface ChatMessageRepository {

    ChatMessage save(ChatMessage message);

    /**
     * 대화에서 id가 beforeId보다 작은(먼저 쓴) 메시지를 최근 것부터 pageable 크기만큼.
     * 목록으로 받아 전체 개수(count 쿼리)를 세지 않는다
     */
    List<ChatMessage> findByConversationIdAndIdLessThanOrderByIdDesc(Long conversationId, Long beforeId, Pageable pageable);

    /** 대화의 메시지를 쿼리 하나로 모두 지운다. 지운 행 수를 돌려준다 */
    int deleteByConversationId(Long conversationId);

    /** 회원의 모든 대화에 있는 메시지를 쿼리 하나로 모두 지운다. 지운 행 수를 돌려준다 */
    int deleteByUserId(Long userId);
}
