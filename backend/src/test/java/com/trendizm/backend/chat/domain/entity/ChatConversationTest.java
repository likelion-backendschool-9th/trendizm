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
    @DisplayName("이모지는 눈에 보이는 한 글자로 세고 반으로 자르지 않는다(가족·국기·피부색처럼 여러 코드 포인트인 이모지 포함)")
    void 제목_이모지() {
        assertThat(ChatConversation.titleOf("😀".repeat(31))).isEqualTo("😀".repeat(30) + "…");
        for (String emoji : new String[] {"👨‍👩‍👧", "🇰🇷", "👍🏽"}) {
            // 29글자 뒤 30번째 글자가 여러 코드 포인트 이모지다
            String question = "가".repeat(29) + emoji + "나";

            assertThat(ChatConversation.titleOf(question)).isEqualTo("가".repeat(29) + emoji + "…");
            assertThat(ChatConversation.titleOf("가".repeat(29) + emoji)).isEqualTo("가".repeat(29) + emoji);
        }
    }

    @Test
    @DisplayName("한 글자가 여러 칸인 이모지만 있으면 30글자 전이라도 칼럼 길이(100칸) 안에서 글자 경계로 자른다")
    void 제목_칼럼_길이() {
        String family = "👨‍👩‍👧";

        String title = ChatConversation.titleOf(family.repeat(30));

        assertThat(title.length()).isLessThanOrEqualTo(100);
        assertThat(title).isEqualTo(family.repeat(99 / family.length()) + "…");
    }

    @Test
    @DisplayName("전각 공백·줄바꿈 없는 공백·탭도 공백 하나로 합친다")
    void 제목_유니코드_공백() {
        assertThat(ChatConversation.titleOf("\u3000럭키비키\u3000\u00A0\t뜻\r\n뭐야?\u3000"))
                .isEqualTo("럭키비키 뜻 뭐야?");
    }

    @Test
    @DisplayName("질문 메시지는 grounded를 넘겨도 false로 저장한다(근거는 답변에만 있다)")
    void 질문은_근거_없음() {
        assertThat(ChatMessage.create(1L, ChatRole.USER, "질문", true).isGrounded()).isFalse();
        assertThat(ChatMessage.create(1L, ChatRole.ASSISTANT, "답변", true).isGrounded()).isTrue();
    }
}
