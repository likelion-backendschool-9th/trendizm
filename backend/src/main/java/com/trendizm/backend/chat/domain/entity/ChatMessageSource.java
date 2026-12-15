package com.trendizm.backend.chat.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * chat_message_sources 테이블. 답변이 근거로 쓴 문서 하나.
 * - target은 근거 대상 테이블 이름(엔티티의 TABLE_NAME 상수, 예: memes)이고, target_id는 그 id다(FK 없음).
 * - similarity는 질문과 문서의 유사도(코사인, 1에 가까울수록 비슷함)다.
 * - 답변 메시지는 id만 저장한다. 대화를 지우면 서비스가 함께 지운다.
 */
@Entity
@Table(name = "chat_message_sources", indexes =
        @Index(name = "idx_chat_message_sources_message", columnList = "message_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatMessageSource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "message_id", nullable = false)
    private Long messageId;

    @Column(nullable = false, length = 30)
    private String target;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(nullable = false)
    private double similarity;

    private ChatMessageSource(Long messageId, String target, Long targetId, double similarity) {
        this.messageId = messageId;
        this.target = target;
        this.targetId = targetId;
        this.similarity = similarity;
    }

    public static ChatMessageSource create(Long messageId, String target, Long targetId, double similarity) {
        return new ChatMessageSource(messageId, target, targetId, similarity);
    }
}
