package com.trendizm.backend.chat.domain.entity;

import com.trendizm.backend.chat.domain.enums.ChatRole;
import com.trendizm.backend.global.entity.BaseCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * chat_messages 테이블. 대화 안의 질문 하나 또는 답변 하나.
 * - 대화 안에서는 id 순서가 곧 메시지 순서다.
 * - grounded는 답변이 등록된 문서(근거)를 바탕으로 했는지다. false면 화면에 "근거 없음"을 보인다. 질문은 항상 false.
 * - 대화는 id만 저장한다. 대화를 지우면 서비스가 메시지와 근거를 함께 지운다.
 */
@Entity
@Table(name = "chat_messages", indexes =
        @Index(name = "idx_chat_messages_conversation", columnList = "conversation_id, id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatMessage extends BaseCreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "conversation_id", nullable = false)
    private Long conversationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ChatRole role;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    @Column(nullable = false)
    private boolean grounded;

    private ChatMessage(Long conversationId, ChatRole role, String content, boolean grounded) {
        this.conversationId = conversationId;
        this.role = role;
        this.content = content;
        this.grounded = grounded;
    }

    /** 질문이면 grounded는 무시하고 false로 둔다 */
    public static ChatMessage create(Long conversationId, ChatRole role, String content, boolean grounded) {
        return new ChatMessage(conversationId, role, content, role == ChatRole.ASSISTANT && grounded);
    }
}
