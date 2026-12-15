package com.trendizm.backend.chat.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;

import com.trendizm.backend.chat.application.port.ChatService;
import com.trendizm.backend.chat.application.port.out.ChatConversationRepository;
import com.trendizm.backend.chat.application.port.out.ChatMessageRepository;
import com.trendizm.backend.chat.application.port.out.ChatMessageSourceRepository;
import com.trendizm.backend.chat.domain.entity.ChatConversation;
import com.trendizm.backend.chat.domain.entity.ChatMessage;
import com.trendizm.backend.chat.domain.entity.ChatMessageSource;
import com.trendizm.backend.chat.domain.enums.ChatRole;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;

/**
 * 탈퇴 30일이 지난 회원의 익명화와, 그때 챗봇 대화도 지워지는지 검사한다.
 * 회원마다 트랜잭션이 따로라서 @Transactional을 붙이지 않고, 테스트가 끝나면 테이블을 비운다.
 */
@SpringBootTest
@Sql(statements = {"DELETE FROM chat_message_sources", "DELETE FROM chat_messages", "DELETE FROM chat_conversations",
        "DELETE FROM users"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class WithdrawnMemberChatCleanupTest {

    private static final Instant NOW = Instant.parse("2026-12-02T19:00:00Z");

    @Autowired
    private MemberService memberService;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private ChatConversationRepository conversationRepository;

    @Autowired
    private ChatMessageRepository messageRepository;

    @Autowired
    private ChatMessageSourceRepository sourceRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoSpyBean
    private ChatService chatService;

    /** 근거 있는 답변이 하나 있는 대화를 count개 가진 회원. withdrawnDays가 null이면 활동 중 */
    private Long member(String name, Integer withdrawnDays, int count) {
        Member member = Member.create(name + "@test.com", "encoded", name, false);
        if (withdrawnDays != null) {
            member.withdraw(NOW.minus(Duration.ofDays(withdrawnDays)));
        }
        Long id = memberRepository.save(member).getId();
        for (int i = 0; i < count; i++) {
            Long conversationId = conversationRepository.save(
                    ChatConversation.create(id, "질문", LocalDateTime.of(2026, 11, 1, 9, 0))).getId();
            messageRepository.save(ChatMessage.create(conversationId, ChatRole.USER, "질문", false));
            Long answerId = messageRepository.save(
                    ChatMessage.create(conversationId, ChatRole.ASSISTANT, "답변", true)).getId();
            sourceRepository.save(ChatMessageSource.create(answerId, "memes", 1L, 0.9));
        }
        return id;
    }

    private long conversations(Long userId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM chat_conversations WHERE user_id = ?", Long.class, userId);
    }

    private long count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    private boolean anonymized(Long id) {
        return memberRepository.findById(id).orElseThrow().isAnonymized();
    }

    private String email(Long id) {
        return memberRepository.findById(id).orElseThrow().getEmail();
    }

    @Test
    @DisplayName("탈퇴 30일이 지난 회원만 익명화하고, 같은 이메일로 다시 가입할 수 있게 된다")
    void 탈퇴_30일_익명화() {
        Long expired = member("expired", 31, 0);
        Long recent = member("recent", 29, 0);
        Long active = member("active", null, 0);

        assertThat(memberService.anonymizeExpiredWithdrawals(NOW)).isEqualTo(1);

        assertThat(anonymized(expired)).isTrue();
        assertThat(email(expired)).isEqualTo("withdrawn-" + expired);
        assertThat(anonymized(recent)).isFalse();
        assertThat(email(recent)).isEqualTo("recent@test.com");
        assertThat(anonymized(active)).isFalse();
        assertThat(email(active)).isEqualTo("active@test.com");

        Long newId = memberService.register(new RegisterMemberCommand("expired@test.com", "encoded", "새회원", false));
        assertThat(newId).isNotEqualTo(expired);
    }

    @Test
    @DisplayName("이미 익명화한 회원은 다시 세지 않는다")
    void 익명화_중복_없음() {
        member("expired", 31, 0);

        assertThat(memberService.anonymizeExpiredWithdrawals(NOW)).isEqualTo(1);
        assertThat(memberService.anonymizeExpiredWithdrawals(NOW.plus(Duration.ofDays(1)))).isZero();
    }

    @Test
    @DisplayName("익명화한 회원의 대화·메시지·근거만 모두 지우고, 탈퇴 30일 안이거나 활동 중인 회원의 대화는 그대로 둔다")
    void 대화_삭제() {
        Long expired = member("expired", 31, 2);
        Long recent = member("recent", 29, 1);
        Long active = member("active", null, 1);

        assertThat(memberService.anonymizeExpiredWithdrawals(NOW)).isEqualTo(1);

        assertThat(anonymized(expired)).isTrue();
        assertThat(conversations(expired)).isZero();
        assertThat(conversations(recent)).isEqualTo(1);
        assertThat(conversations(active)).isEqualTo(1);
        assertThat(count("chat_messages")).isEqualTo(4);
        assertThat(count("chat_message_sources")).isEqualTo(2);
    }

    @Test
    @DisplayName("한 회원의 대화 삭제가 실패하면 그 회원만 익명화가 취소되고, 다음 실행에서 다시 처리한다")
    void 한_명만_실패() {
        Long failing = member("failing", 40, 1);
        Long fine = member("fine", 31, 1);
        doThrow(new IllegalStateException("삭제 실패")).when(chatService).deleteAllConversations(failing);

        assertThat(memberService.anonymizeExpiredWithdrawals(NOW)).isEqualTo(1);

        assertThat(anonymized(failing)).isFalse();
        assertThat(email(failing)).isEqualTo("failing@test.com");
        assertThat(conversations(failing)).isEqualTo(1);
        assertThat(anonymized(fine)).isTrue();
        assertThat(conversations(fine)).isZero();

        reset(chatService);
        assertThat(memberService.anonymizeExpiredWithdrawals(NOW.plus(Duration.ofHours(1)))).isEqualTo(1);
        assertThat(anonymized(failing)).isTrue();
        assertThat(conversations(failing)).isZero();
    }

    @Test
    @DisplayName("익명화할 회원이 없으면 대화를 건드리지 않는다")
    void 대상_없음() {
        member("recent", 29, 1);

        assertThat(memberService.anonymizeExpiredWithdrawals(NOW)).isZero();

        verify(chatService, never()).deleteAllConversations(anyLong());
    }
}
