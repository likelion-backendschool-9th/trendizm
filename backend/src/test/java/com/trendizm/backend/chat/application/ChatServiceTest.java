package com.trendizm.backend.chat.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.chat.application.dto.ChatAnswerSourceResponse;
import com.trendizm.backend.chat.application.dto.ChatConversationMessagesResponse;
import com.trendizm.backend.chat.application.dto.ChatConversationsResponse;
import com.trendizm.backend.chat.application.dto.ChatMessageResponse;
import com.trendizm.backend.chat.application.exception.ChatErrorCode;
import com.trendizm.backend.chat.application.port.ChatService;
import com.trendizm.backend.chat.application.port.out.ChatConversationRepository;
import com.trendizm.backend.chat.application.port.out.ChatMessageRepository;
import com.trendizm.backend.chat.application.port.out.ChatMessageSourceRepository;
import com.trendizm.backend.chat.domain.entity.ChatConversation;
import com.trendizm.backend.chat.domain.entity.ChatMessage;
import com.trendizm.backend.chat.domain.entity.ChatMessageSource;
import com.trendizm.backend.chat.domain.enums.ChatRole;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 대화·메시지·근거는 저장소로 직접 만든다. 질문을 받아 답을 만드는 흐름은 다음 PR(RAG 답변)에서 시험한다 */
@SpringBootTest
@Transactional
class ChatServiceTest {

    private static final Long ME = 1L;
    private static final Long OTHER = 2L;
    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 9, 0);

    @Autowired
    private ChatService chatService;

    @Autowired
    private ChatConversationRepository conversationRepository;

    @Autowired
    private ChatMessageRepository messageRepository;

    @Autowired
    private ChatMessageSourceRepository sourceRepository;

    @Autowired
    private MemeRepository memeRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    /** 내 대화: 질문 → 근거 있는 답변(근거 2개) → 질문 → 근거 없는 답변 */
    private ChatConversation mine;
    private Meme lucky;
    private Meme mindset;

    @BeforeEach
    void setUp() {
        lucky = memeRepository.save(Meme.create("럭키비키", ME, "https://youtube.com/watch?v=lucky01", "원영적 사고"));
        mindset = memeRepository.save(Meme.create("중꺾마", ME, "https://youtube.com/watch?v=mindset", null));
        mine = conversationRepository.save(ChatConversation.create(ME, "럭키비키 뜻이 뭐야?", T0));
        message(mine, ChatRole.USER, "럭키비키 뜻이 뭐야?", false);
        ChatMessage answer = message(mine, ChatRole.ASSISTANT, "긍정적으로 생각하는 말이에요.", true);
        sourceRepository.save(ChatMessageSource.create(answer.getId(), "memes", mindset.getId(), 0.71));
        sourceRepository.save(ChatMessageSource.create(answer.getId(), "memes", lucky.getId(), 0.83));
        message(mine, ChatRole.USER, "그거 어디서 나왔어?", false);
        message(mine, ChatRole.ASSISTANT, "등록된 문서가 없어요.", false);
    }

    private ChatMessage message(ChatConversation conversation, ChatRole role, String content, boolean grounded) {
        return messageRepository.save(ChatMessage.create(conversation.getId(), role, content, grounded));
    }

    /** 대화 행 삭제는 커밋(flush) 때 DB로 나가므로, JDBC로 세기 전에 내보낸다 */
    private List<ChatMessageResponse> messagesOf(Long userId, Long conversationId) {
        return chatService.getMessages(userId, conversationId, null, 50).messages();
    }

    private long count(String table) {
        entityManager.flush();
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    private static void assertNotFound(Runnable call) {
        assertThatThrownBy(call::run).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ChatErrorCode.CHAT_CONVERSATION_NOT_FOUND);
    }

    @Test
    @DisplayName("대화 목록은 내 대화만, 마지막 메시지 시각 최신순이고 같으면 나중에 만든 대화가 먼저다")
    void 대화_목록() {
        ChatConversation latest = conversationRepository.save(ChatConversation.create(ME, "가장 최근", T0.plusHours(2)));
        ChatConversation sameTimeLater = conversationRepository.save(ChatConversation.create(ME, "같은 시각", T0));
        conversationRepository.save(ChatConversation.create(OTHER, "남의 대화", T0.plusHours(5)));

        PageResponse<ChatConversationsResponse> page = chatService.getConversations(ME, 0, 20);

        assertThat(page.content()).extracting(ChatConversationsResponse::id)
                .containsExactly(latest.getId(), sameTimeLater.getId(), mine.getId());
        assertThat(page.content().getLast().title()).isEqualTo("럭키비키 뜻이 뭐야?");
        assertThat(page.content().getLast().lastMessageAt()).isEqualTo(T0);
    }

    @Test
    @DisplayName("메시지는 쓴 순서대로이고, 근거는 그 답변에만 유사도 높은 순으로 붙는다")
    void 메시지() {
        List<ChatMessageResponse> messages = messagesOf(ME, mine.getId());

        assertThat(messages).extracting(ChatMessageResponse::role)
                .containsExactly("user", "assistant", "user", "assistant");
        assertThat(messages).extracting(ChatMessageResponse::grounded).containsExactly(false, true, false, false);
        assertThat(messages.get(1).sources()).extracting(ChatAnswerSourceResponse::word).containsExactly("럭키비키", "중꺾마");
        assertThat(messages.get(1).sources().getFirst()).isEqualTo(new ChatAnswerSourceResponse(
                "memes", lucky.getId(), 0.83, "럭키비키", "원영적 사고", "https://youtube.com/watch?v=lucky01", false));
        assertThat(messages.get(0).sources()).isEmpty();
        assertThat(messages.get(3).sources()).isEmpty();
    }

    @Test
    @DisplayName("답변한 뒤에 숨긴 문서는 근거에서 빠지고, 근거로 답했다는 표시(grounded)는 그대로다")
    void 숨긴_근거() {
        lucky.hide();

        ChatMessageResponse answer = messagesOf(ME, mine.getId()).get(1);

        assertThat(answer.sources()).extracting(ChatAnswerSourceResponse::word).containsExactly("중꺾마");
        assertThat(answer.grounded()).isTrue();
    }

    @Test
    @DisplayName("메시지는 최근 것부터 size개씩 끊어 주고, 묶음 안은 쓴 순서다. 첫 메시지 id를 before로 넘기면 그 이전 묶음이다")
    void 메시지_끊어_읽기() {
        ChatConversationMessagesResponse latest = chatService.getMessages(ME, mine.getId(), null, 3);

        assertThat(latest.hasMore()).isTrue();
        assertThat(latest.messages()).extracting(ChatMessageResponse::content)
                .containsExactly("긍정적으로 생각하는 말이에요.", "그거 어디서 나왔어?", "등록된 문서가 없어요.");
        assertThat(latest.messages().getFirst().sources()).hasSize(2);

        ChatConversationMessagesResponse older = chatService.getMessages(ME, mine.getId(), latest.messages().getFirst().id(), 3);

        assertThat(older.hasMore()).isFalse();
        assertThat(older.messages()).extracting(ChatMessageResponse::content).containsExactly("럭키비키 뜻이 뭐야?");
        assertThat(chatService.getMessages(ME, mine.getId(), older.messages().getFirst().id(), 3))
                .isEqualTo(new ChatConversationMessagesResponse(List.of(), false));
    }

    @Test
    @DisplayName("메시지가 딱 size개면 hasMore는 false다")
    void 메시지_딱_맞음() {
        ChatConversationMessagesResponse all = chatService.getMessages(ME, mine.getId(), null, 4);

        assertThat(all.messages()).hasSize(4);
        assertThat(all.hasMore()).isFalse();
    }

    @Test
    @DisplayName("메시지가 없는 대화는 빈 목록이다")
    void 빈_대화() {
        ChatConversation empty = conversationRepository.save(ChatConversation.create(ME, "빈 대화", T0));

        assertThat(chatService.getMessages(ME, empty.getId(), null, 50)).isEqualTo(new ChatConversationMessagesResponse(List.of(), false));
    }

    @Test
    @DisplayName("남의 대화와 없는 대화는 메시지 조회·삭제 모두 CHAT_CONVERSATION_NOT_FOUND이고, 남의 대화는 지워지지 않는다")
    void 남의_대화() {
        assertNotFound(() -> messagesOf(OTHER, mine.getId()));
        assertNotFound(() -> chatService.deleteConversation(OTHER, mine.getId()));
        assertNotFound(() -> messagesOf(ME, -1L));
        assertNotFound(() -> chatService.deleteConversation(ME, -1L));

        assertThat(messagesOf(ME, mine.getId())).hasSize(4);
    }

    @Test
    @DisplayName("이미 지워진 대화를 다시 지우면(동시에 두 번 지운 늦은 쪽) 500이 아니라 CHAT_CONVERSATION_NOT_FOUND다")
    void 이미_지운_대화() {
        // 먼저 끝난 삭제 요청을 흉내 낸다: 대화 행이 DB에서 이미 사라진 상태
        entityManager.flush();
        jdbcTemplate.update("DELETE FROM chat_conversations WHERE id = ?", mine.getId());

        assertNotFound(() -> chatService.deleteConversation(ME, mine.getId()));
        // 늦은 쪽은 메시지·근거를 지우지 않는다(대화를 지운 쪽이 지운다)
        assertThat(count("chat_messages")).isEqualTo(4);
    }

    @Test
    @DisplayName("대화를 지우면 그 대화의 메시지와 근거도 함께 지워지고, 다른 대화는 그대로다")
    void 대화_삭제() {
        ChatConversation kept = conversationRepository.save(ChatConversation.create(ME, "남길 대화", T0));
        ChatMessage keptAnswer = message(kept, ChatRole.ASSISTANT, "남는 답변", true);
        sourceRepository.save(ChatMessageSource.create(keptAnswer.getId(), "memes", lucky.getId(), 0.9));

        chatService.deleteConversation(ME, mine.getId());

        assertThat(count("chat_conversations")).isEqualTo(1);
        assertThat(count("chat_messages")).isEqualTo(1);
        assertThat(count("chat_message_sources")).isEqualTo(1);
        assertNotFound(() -> messagesOf(ME, mine.getId()));
        assertThat(messagesOf(ME, kept.getId())).singleElement()
                .satisfies(message -> assertThat(message.sources()).hasSize(1));
    }

    @Test
    @DisplayName("대화를 비우면 내 대화만 모두 지워지고 남의 대화는 그대로다. 지울 대화가 없어도 오류가 나지 않는다")
    void 대화_비우기() {
        conversationRepository.save(ChatConversation.create(ME, "내 다른 대화", T0));
        ChatConversation others = conversationRepository.save(ChatConversation.create(OTHER, "남의 대화", T0));
        message(others, ChatRole.USER, "남의 질문", false);

        chatService.deleteAllConversations(ME);
        chatService.deleteAllConversations(ME);

        assertThat(chatService.getConversations(ME, 0, 20).content()).isEmpty();
        assertThat(count("chat_messages")).isEqualTo(1);
        assertThat(count("chat_message_sources")).isZero();
        assertThat(messagesOf(OTHER, others.getId())).hasSize(1);
    }
}
