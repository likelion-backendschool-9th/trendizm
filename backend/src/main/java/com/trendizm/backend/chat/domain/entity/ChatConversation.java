package com.trendizm.backend.chat.domain.entity;

import com.trendizm.backend.global.entity.BaseCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.text.BreakIterator;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * chat_conversations 테이블. 회원 한 명의 AI 챗봇 대화 하나.
 * - 제목은 첫 질문 앞 TITLE_LENGTH(30)글자다. AI로 만들지 않는다. 넘으면 "…"을 붙인다(titleOf 참고).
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

    /** 제목에 쓰는 첫 질문 글자 수. 눈에 보이는 한 글자(그래핌)로 센다. 예: 👨‍👩‍👧, 🇰🇷, 👍🏽은 각각 한 글자 */
    public static final int TITLE_LENGTH = 30;

    /** 제목 칼럼 길이 */
    static final int TITLE_COLUMN_LENGTH = 100;

    static final String ELLIPSIS = "…";

    /** 유니코드 공백 전체. \\s는 전각 공백(U+3000)·줄바꿈 없는 공백(U+00A0)을 못 잡는다 */
    private static final Pattern WHITESPACE = Pattern.compile("\\p{IsWhite_Space}+");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** 30글자 + "…". 이모지는 한 글자가 여러 칸이라, 칼럼을 넘지 않게 titleOf가 칸 수로도 자른다 */
    @Column(nullable = false, length = TITLE_COLUMN_LENGTH)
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
     * 첫 질문으로 제목을 만든다. 공백 문자(줄바꿈·전각 공백 포함)가 이어지면 공백 하나로 바꾸고, 앞 30글자만 쓴다.
     * - 글자는 그래핌(눈에 보이는 한 글자)으로 센다. 코드 포인트로 세면 👨‍👩‍👧처럼 여러 코드 포인트로 된 이모지가
     *   경계에 걸려 반으로 잘린다.
     * - 그래핌 하나가 UTF-16 여러 칸일 수 있어(👨‍👩‍👧은 8칸), "…"까지 칼럼 길이(100칸)를 넘지 않는 곳에서도 멈춘다.
     *   UTF-16 칸 수 이하이면 PostgreSQL이 세는 글자 수(코드 포인트)도 넘지 않는다.
     * 예: "럭키비키 \u3000 뜻이\n뭐야?" → "럭키비키 뜻이 뭐야?"
     */
    static String titleOf(String question) {
        String text = WHITESPACE.matcher(question).replaceAll(" ").strip();
        BreakIterator graphemes = BreakIterator.getCharacterInstance(Locale.ROOT);
        graphemes.setText(text);
        int maxChars = TITLE_COLUMN_LENGTH - ELLIPSIS.length();
        int end = 0;
        int count = 0;
        for (int next = graphemes.next(); next != BreakIterator.DONE; next = graphemes.next()) {
            if (count == TITLE_LENGTH || next > maxChars) {
                return text.substring(0, end) + ELLIPSIS;
            }
            end = next;
            count++;
        }
        return text;
    }
}
