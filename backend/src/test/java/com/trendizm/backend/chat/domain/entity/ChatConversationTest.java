package com.trendizm.backend.chat.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.chat.domain.enums.ChatRole;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChatConversationTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 12, 0);

    @Test
    @DisplayName("대화 제목은 첫 질문이고, 줄바꿈·연속 공백은 공백 하나로 바꾼다. 마지막 메시지 시각은 시작 시각이다")
    void 제목() {
        ChatConversation conversation = ChatConversation.create(1L, "  럭키비키   뜻이\n뭐야?  ", NOW);

        assertThat(conversation.getTitle()).isEqualTo("럭키비키 뜻이 뭐야?");
        assertThat(conversation.getUserId()).isEqualTo(1L);
        assertThat(conversation.getLastMessageAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("30글자까지는 그대로, 넘으면 앞 30글자 + \"…\"이다")
    void 제목_길이() {
        String thirty = "가".repeat(30);

        assertThat(ChatConversation.titleOf(thirty)).isEqualTo(thirty);
        assertThat(ChatConversation.titleOf(thirty + "나")).isEqualTo(thirty + "…");
    }

    @Test
    @DisplayName("이모지는 한 글자로 세고 반으로 자르지 않는다")
    void 제목_이모지() {
        String emojis = "😀".repeat(31);

        String title = ChatConversation.titleOf(emojis);

        assertThat(title).isEqualTo("😀".repeat(30) + "…");
        assertThat(title.codePointCount(0, title.length())).isEqualTo(31);
    }

    @Test
    @DisplayName("질문 메시지는 grounded를 넘겨도 false로 저장한다(근거는 답변에만 있다)")
    void 질문은_근거_없음() {
        assertThat(ChatMessage.create(1L, ChatRole.USER, "질문", true).isGrounded()).isFalse();
        assertThat(ChatMessage.create(1L, ChatRole.ASSISTANT, "답변", true).isGrounded()).isTrue();
    }
}
