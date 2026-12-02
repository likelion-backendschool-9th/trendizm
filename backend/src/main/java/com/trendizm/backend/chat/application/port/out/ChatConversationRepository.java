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

    /**
     * 회원 본인의 대화를 쿼리 하나로 지운다. 지운 행 수를 돌려준다(없거나 남의 대화거나 이미 지워졌으면 0).
     * 엔티티를 읽고 지우면, 같은 대화를 동시에 두 번 지울 때 늦은 쪽이 커밋하며 0행을 지워 예외(500)가 난다
     */
    int deleteByIdAndUserId(Long id, Long userId);

    /** 회원의 대화를 쿼리 하나로 모두 지운다. 지운 행 수를 돌려준다 */
    int deleteByUserId(Long userId);
}
