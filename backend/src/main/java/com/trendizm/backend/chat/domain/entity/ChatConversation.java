package com.trendizm.backend.chat.domain.entity;

import com.trendizm.backend.global.entity.BaseCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * chat_conversations 테이블. 회원 한 명의 AI 챗봇 대화 하나.
 * - 제목은 첫 질문 앞 TITLE_LENGTH(30)글자다. AI로 만들지 않는다. 넘으면 "…"을 붙인다.
 * - 목록은 last_message_at 최신순이다. updated_at을 쓰지 않는 까닭: 메시지는 다른 테이블에 쌓여서
 *   대화 행 자체는 바뀌지 않으므로, 마지막 메시지 시각을 따로 저장해야 한다.
 * - 회원은 id만 저장한다(다른 도메인 테이블). 남의 대화는 조회·삭제할 때 없는 것처럼 404로 본다.
 */
@Entity
@Table(name = "chat_conversations", indexes =
        @Index(name = "idx_chat_conversations_user", columnList = "user_id, last_message_at"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatConversation extends BaseCreatedEntity {

    /** 제목에 쓰는 첫 질문 글자 수(이모지도 한 글자로 센다) */
    public static final int TITLE_LENGTH = 30;

    static final String ELLIPSIS = "…";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** 30글자 + "…". 이모지처럼 두 칸(UTF-16)을 쓰는 글자가 있어도 들어가게 넉넉히 잡는다 */
    @Column(nullable = false, length = 100)
    private String title;

    /** 마지막 메시지 시각. 대화 목록 정렬에 쓴다 */
    @Column(name = "last_message_at", nullable = false)
    private LocalDateTime lastMessageAt;

    private ChatConversation(Long userId, String title, LocalDateTime startedAt) {
        this.userId = userId;
        this.title = title;
        this.lastMessageAt = startedAt;
    }

    /** 첫 질문으로 대화를 연다. 질문이 비었는지는 요청 검증과 서비스가 먼저 본다 */
    public static ChatConversation create(Long userId, String firstQuestion, LocalDateTime startedAt) {
        return new ChatConversation(userId, titleOf(firstQuestion), startedAt);
    }

    /**
     * 첫 질문으로 제목을 만든다. 줄바꿈·연속 공백은 공백 하나로 바꾸고, 앞 30글자만 쓴다.
     * 글자는 코드 포인트로 세서 이모지를 반으로 자르지 않는다.
     * 예: "럭키비키   뜻이\n뭐야?" → "럭키비키 뜻이 뭐야?"
     */
    static String titleOf(String question) {
        String text = question.strip().replaceAll("\\s+", " ");
        if (text.codePointCount(0, text.length()) <= TITLE_LENGTH) {
            return text;
        }
        return text.substring(0, text.offsetByCodePoints(0, TITLE_LENGTH)) + ELLIPSIS;
    }
}
