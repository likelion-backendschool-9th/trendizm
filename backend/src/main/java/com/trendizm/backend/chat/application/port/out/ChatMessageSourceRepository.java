package com.trendizm.backend.chat.application.port.out;

import com.trendizm.backend.chat.domain.entity.ChatMessageSource;
import java.util.Collection;
import java.util.List;

/** 구현체는 adapter/out/persistence/JpaChatMessageSourceRepository (Spring Data가 자동 구현) */
public interface ChatMessageSourceRepository {

    ChatMessageSource save(ChatMessageSource source);

    /** 여러 답변의 근거를 한 번에(메시지마다 따로 조회하지 않게) */
    List<ChatMessageSource> findByMessageIdIn(Collection<Long> messageIds);

    /** 대화의 모든 답변 근거를 쿼리 하나로 지운다. 지운 행 수를 돌려준다 */
    int deleteByConversationId(Long conversationId);

    /** 회원의 모든 대화에 있는 답변 근거를 쿼리 하나로 모두 지운다. 지운 행 수를 돌려준다 */
    int deleteByUserId(Long userId);
}
