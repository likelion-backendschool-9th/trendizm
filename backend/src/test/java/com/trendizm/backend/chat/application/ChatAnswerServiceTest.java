package com.trendizm.backend.chat.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.trendizm.backend.chat.application.dto.ChatAnswerResponse;
import com.trendizm.backend.chat.application.dto.ChatAnswerSourceResponse;
import com.trendizm.backend.chat.application.dto.ChatMessageResponse;
import com.trendizm.backend.chat.application.dto.ChatQuotaResponse;
import com.trendizm.backend.chat.application.dto.command.AskQuestionCommand;
import com.trendizm.backend.chat.application.exception.ChatErrorCode;
import com.trendizm.backend.chat.application.port.ChatAnswerListener;
import com.trendizm.backend.chat.application.port.ChatAnswerService;
import com.trendizm.backend.chat.application.port.ChatService;
import com.trendizm.backend.chat.application.port.in.ChatAnswerServiceImpl;
import com.trendizm.backend.chat.application.port.out.external.AnswerGenerator;
import com.trendizm.backend.chat.application.port.out.external.ChatCancelStore;
import com.trendizm.backend.chat.application.port.out.external.ChatQuotaStore;
import com.trendizm.backend.chat.application.port.out.external.ChatTurn;
import com.trendizm.backend.chat.support.InMemoryChatCancelStore;
import com.trendizm.backend.chat.support.InMemoryChatQuotaStore;
import com.trendizm.backend.embedding.application.dto.EmbeddingMatchResponse;
import com.trendizm.backend.embedding.application.exception.EmbeddingErrorCode;
import com.trendizm.backend.embedding.application.port.EmbeddingService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.lookup.application.dto.MemeSourceLinkResponse;
import com.trendizm.backend.lookup.application.dto.MemeSourceResponse;
import com.trendizm.backend.lookup.application.port.MemeSourceService;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

/**
 * AI(답변 생성·임베딩)와 lookup은 mock으로 바꿔 실제로 부르지 않는다.
 * 답변은 다른 스레드에서 만들고 따로 커밋하므로 @Transactional을 붙이지 않고, 테스트가 끝나면 테이블을 비운다.
 */
@SpringBootTest
@TestPropertySource(properties = {"trendizm.chat.daily-limit=2", "trendizm.chat.global-daily-limit=25"})
@Sql(statements = {"DELETE FROM chat_message_sources", "DELETE FROM chat_messages", "DELETE FROM chat_conversations"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ChatAnswerServiceTest {

    private static final Long ME = 1L;
    private static final Long OTHER = 2L;
    /** 질문마다 새로 만드는 값. 한 테스트에서 여러 번 질문하면 ask가 새로 만든다 */
    private String requestId;
    private static final MemeSourceResponse LUCKY = new MemeSourceResponse(10L, "럭키비키", "원영적 사고", "https://youtu.be/1", false,
            List.of(new MemeSourceResponse.Opinion("긍정", "좋게 보는 말", 9, 1)));

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        InMemoryChatQuotaStore inMemoryChatQuotaStore() {
            return new InMemoryChatQuotaStore();
        }

        @Bean
        @Primary
        InMemoryChatCancelStore inMemoryChatCancelStore() {
            return new InMemoryChatCancelStore();
        }
    }

    @Autowired
    private ChatAnswerService chatAnswerService;

    @Autowired
    private ChatService chatService;

    @Autowired
    private ChatQuotaStore quotaStore;

    @Autowired
    private ChatCancelStore cancelStore;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private EmbeddingService embeddingService;

    @MockitoBean
    private MemeSourceService memeSourceService;

    @MockitoBean
    private AnswerGenerator answerGenerator;

    /** 받은 것을 모아 두는 화면 역할 */
    private static class Screen implements ChatAnswerListener {
        private final List<String> parts = new ArrayList<>();
        private final CountDownLatch finished = new CountDownLatch(1);
        private volatile List<ChatAnswerSourceResponse> sources;
        private volatile ChatAnswerResponse result;
        private volatile ErrorCode error;
        private volatile boolean connected = true;

        @Override
        public void onSources(List<ChatAnswerSourceResponse> sources) {
            this.sources = sources;
        }

        @Override
        public boolean onDelta(String text) {
            parts.add(text);
            return connected;
        }

        @Override
        public void onDone(ChatAnswerResponse result) {
            this.result = result;
            finished.countDown();
        }

        @Override
        public void onError(ErrorCode errorCode) {
            this.error = errorCode;
            finished.countDown();
        }
    }

    @BeforeEach
    void setUp() {
        quota().clear();
        cancels().fail(false);
        when(embeddingService.isEnabled()).thenReturn(true);
        when(embeddingService.search(eq("memes"), anyString(), anyInt()))
                .thenReturn(List.of(new EmbeddingMatchResponse(10L, 0.83), new EmbeddingMatchResponse(11L, 0.41)));
        when(memeSourceService.getSources(anyList())).thenAnswer(invocation ->
                invocation.<List<Long>>getArgument(0).contains(10L) ? List.of(LUCKY) : List.of());
        when(memeSourceService.getLinks(anyCollection())).thenReturn(
                List.of(new MemeSourceLinkResponse(10L, "럭키비키", "원영적 사고", "https://youtu.be/1", false)));
        answers("긍정적으로 ", "생각하는 말이에요.");
    }

    private InMemoryChatQuotaStore quota() {
        return (InMemoryChatQuotaStore) quotaStore;
    }

    private InMemoryChatCancelStore cancels() {
        return (InMemoryChatCancelStore) cancelStore;
    }

    private int usedToday(Long userId) {
        return quota().used(userId, LocalDate.now(ZoneId.of("Asia/Seoul")));
    }

    /** 서버 전체 수는 태평양 날짜로 센다(Gemini 하루 한도 초기화 기준) */
    private int usedGlobalToday() {
        return quota().usedGlobal(LocalDate.now(ZoneId.of("America/Los_Angeles")));
    }

    private void generates(Answer<Boolean> answer) {
        // when(...)으로 다시 설정하면 앞서 설정한 동작이 null 인자로 한 번 실행되므로 doAnswer를 쓴다
        doAnswer(answer).when(answerGenerator).streamAnswer(anyList(), anyString(), anyList(), any(), any());
    }

    /** 넘겨받은 문서를 모두 쓴 답변 */
    private void answers(String... parts) {
        generates(invocation -> {
            invocation.<Consumer<List<MemeSourceResponse>>>getArgument(3).accept(invocation.getArgument(2));
            Predicate<String> onDelta = invocation.getArgument(4);
            for (String part : parts) {
                if (!onDelta.test(part)) {
                    return false;
                }
            }
            return true;
        });
    }

    private Screen ask(Long userId, Long conversationId, String question) {
        return ask(userId, conversationId, question, newRequestId());
    }

    private Screen ask(Long userId, Long conversationId, String question, String requestId) {
        Screen screen = new Screen();
        this.requestId = requestId;
        chatAnswerService.ask(new AskQuestionCommand(userId, conversationId, question, requestId), screen);
        return screen;
    }

    /** 실제 API 형식(AskQuestionRequest.REQUEST_ID)과 같은 16진수 32자 */
    private static String newRequestId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static Screen await(Screen screen) throws InterruptedException {
        assertThat(screen.finished.await(5, TimeUnit.SECONDS)).as("답변이 5초 안에 끝남").isTrue();
        return screen;
    }

    private void awaitUnlocked(Long userId) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (quota().isLocked(userId)) {
            assertThat(System.nanoTime()).as("잠금이 5초 안에 풀림").isLessThan(deadline);
            Thread.sleep(5);
        }
    }

    private long count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    private void assertRejected(Long userId, Long conversationId, ChatErrorCode code) {
        assertThatThrownBy(() -> ask(userId, conversationId, "질문")).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(code);
    }

    @Test
    @DisplayName("새 질문은 기준 유사도 이상인 문서만 근거로 답하고, 대화·질문·답변·근거를 함께 저장한다")
    void 새_대화() throws Exception {
        Screen screen = await(ask(ME, null, "럭키비키 뜻이 뭐야?"));

        assertThat(screen.error).isNull();
        assertThat(screen.sources).containsExactly(
                new ChatAnswerSourceResponse("memes", 10L, 0.83, "럭키비키", "원영적 사고", "https://youtu.be/1", false));
        assertThat(String.join("", screen.parts)).isEqualTo("긍정적으로 생각하는 말이에요.");
        assertThat(screen.result.title()).isEqualTo("럭키비키 뜻이 뭐야?");
        assertThat(screen.result.grounded()).isTrue();
        verify(memeSourceService).getSources(List.of(10L));
        verify(answerGenerator, never()).rewriteQuestion(anyList(), anyString());

        List<ChatMessageResponse> messages =
                chatService.getMessages(ME, screen.result.conversationId(), null, 50).messages();
        assertThat(messages).extracting(ChatMessageResponse::content)
                .containsExactly("럭키비키 뜻이 뭐야?", "긍정적으로 생각하는 말이에요.");
        assertThat(messages.get(1).sources()).singleElement()
                .satisfies(source -> assertThat(source.targetId()).isEqualTo(10L));
        assertThat(usedToday(ME)).isEqualTo(1);
        assertThat(quota().isLocked(ME)).isFalse();
    }

    @Test
    @DisplayName("기준 유사도를 넘는 문서가 없으면 근거 없이 답하고 grounded는 false다. NULL 문자는 지운다")
    void 근거_없음() throws Exception {
        when(embeddingService.search(anyString(), anyString(), anyInt()))
                .thenReturn(List.of(new EmbeddingMatchResponse(11L, 0.649)));
        answers("잘 모르\u0000겠어요.");

        Screen screen = await(ask(ME, null, "없는 말"));

        assertThat(screen.sources).isEmpty();
        assertThat(screen.result.grounded()).isFalse();
        assertThat(chatService.getMessages(ME, screen.result.conversationId(), null, 50).messages().get(1).content())
                .isEqualTo("잘 모르겠어요.");
    }

    @Test
    @DisplayName("유사도 0.699인 문서는 근거로 쓰지 않는다")
    void 유사도_0_699는_근거로_쓰지_않는다() throws Exception {
        when(embeddingService.search(anyString(), anyString(), anyInt()))
                .thenReturn(List.of(new EmbeddingMatchResponse(10L, 0.699)));

        Screen screen = await(ask(ME, null, "럭키비키 뜻이 뭐야?"));

        assertThat(screen.sources).isEmpty();
        assertThat(screen.result.grounded()).isFalse();
        verify(memeSourceService).getSources(List.of());
    }

    @Test
    @DisplayName("유사도 0.70인 문서는 근거로 쓴다")
    void 유사도_0_70은_근거로_쓴다() throws Exception {
        when(embeddingService.search(anyString(), anyString(), anyInt()))
                .thenReturn(List.of(new EmbeddingMatchResponse(10L, 0.70)));

        Screen screen = await(ask(ME, null, "럭키비키 뜻이 뭐야?"));

        assertThat(screen.sources).containsExactly(
                new ChatAnswerSourceResponse("memes", 10L, 0.70, "럭키비키", "원영적 사고", "https://youtu.be/1", false));
        assertThat(screen.result.grounded()).isTrue();
        verify(memeSourceService).getSources(List.of(10L));
    }

    @Test
    @DisplayName("유사도 0.69와 0.71이 함께 오면 0.71만 근거로 넘긴다")
    void 유사도_0_69와_0_71이면_0_71만_근거() throws Exception {
        when(embeddingService.search(anyString(), anyString(), anyInt()))
                .thenReturn(List.of(new EmbeddingMatchResponse(11L, 0.69), new EmbeddingMatchResponse(10L, 0.71)));

        Screen screen = await(ask(ME, null, "럭키비키 뜻이 뭐야?"));

        assertThat(screen.sources).extracting(ChatAnswerSourceResponse::targetId).containsExactly(10L);
        assertThat(screen.sources.getFirst().similarity()).isEqualTo(0.71);
        assertThat(screen.result.grounded()).isTrue();
        verify(memeSourceService).getSources(List.of(10L));
    }

    @Test
    @DisplayName("기준 유사도를 넘었어도 답변에 쓰지 않은 문서는 근거로 보내지도 저장하지도 않는다")
    void 쓴_문서만_근거() throws Exception {
        MemeSourceResponse unrelated = new MemeSourceResponse(11L, "상관없는 말", null, "https://youtu.be/2", false, List.of());
        when(embeddingService.search(anyString(), anyString(), anyInt()))
                .thenReturn(List.of(new EmbeddingMatchResponse(11L, 0.9), new EmbeddingMatchResponse(10L, 0.8)));
        when(memeSourceService.getSources(List.of(11L, 10L))).thenReturn(List.of(unrelated, LUCKY));
        generates(invocation -> {
            invocation.<Consumer<List<MemeSourceResponse>>>getArgument(3).accept(List.of(LUCKY));
            return invocation.<Predicate<String>>getArgument(4).test("답");
        });

        Screen one = await(ask(ME, null, "럭키비키 뜻"));

        assertThat(one.sources).extracting(ChatAnswerSourceResponse::targetId).containsExactly(10L);
        assertThat(one.sources.getFirst().similarity()).isEqualTo(0.8);
        assertThat(one.result.grounded()).isTrue();
        assertThat(count("chat_message_sources")).isEqualTo(1);

        generates(invocation -> {
            invocation.<Consumer<List<MemeSourceResponse>>>getArgument(3).accept(List.of());
            return invocation.<Predicate<String>>getArgument(4).test("아는 내용으로 답");
        });

        Screen none = await(ask(ME, null, "다른 말"));

        assertThat(none.sources).isEmpty();
        assertThat(none.result.grounded()).isFalse();
        assertThat(count("chat_message_sources")).isEqualTo(1);
    }

    @Test
    @DisplayName("이어지는 질문은 다시 쓴 질문으로 검색하고, 답변에는 원래 질문과 최근 메시지를 넘긴다")
    void 이어지는_질문() throws Exception {
        Long conversationId = await(ask(ME, null, "럭키비키 뜻이 뭐야?")).result.conversationId();
        when(answerGenerator.rewriteQuestion(anyList(), eq("그거 어디서 나왔어?"))).thenReturn("럭키비키 유래");

        Screen second = await(ask(ME, conversationId, "그거 어디서 나왔어?"));

        assertThat(second.result.conversationId()).isEqualTo(conversationId);
        verify(embeddingService).search("memes", "럭키비키 유래", 5);
        ArgumentCaptor<List<ChatTurn>> history = ArgumentCaptor.captor();
        verify(answerGenerator).streamAnswer(history.capture(), eq("그거 어디서 나왔어?"), anyList(), any(), any());
        assertThat(history.getValue()).containsExactly(
                new ChatTurn("user", "럭키비키 뜻이 뭐야?"), new ChatTurn("assistant", "긍정적으로 생각하는 말이에요."));
        assertThat(chatService.getMessages(ME, conversationId, null, 50).messages()).hasSize(4);
        assertThat(count("chat_conversations")).isEqualTo(1);
    }

    @Test
    @DisplayName("프롬프트에는 최근 메시지 6개만 오래된 순으로 넣는다")
    void 최근_6개() throws Exception {
        Long conversationId = await(ask(ME, null, "질문0")).result.conversationId();
        for (int i = 1; i <= 8; i++) {
            jdbcTemplate.update("INSERT INTO chat_messages (conversation_id, role, content, grounded, created_at) "
                    + "VALUES (?, 'USER', ?, false, CURRENT_TIMESTAMP)", conversationId, "메시지" + i);
        }
        when(answerGenerator.rewriteQuestion(anyList(), anyString())).thenReturn("다시 쓴 질문");

        await(ask(ME, conversationId, "다음 질문"));

        ArgumentCaptor<List<ChatTurn>> history = ArgumentCaptor.captor();
        verify(answerGenerator).rewriteQuestion(history.capture(), eq("다음 질문"));
        assertThat(history.getValue()).extracting(ChatTurn::content)
                .containsExactly("메시지3", "메시지4", "메시지5", "메시지6", "메시지7", "메시지8");
    }

    @Test
    @DisplayName("답변을 만드는 중에는 같은 회원의 질문을 CHAT_ANSWER_IN_PROGRESS로 막고, 다른 회원은 막지 않는다")
    void 동시_질문() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        generates(invocation -> {
            if ("느린 질문".equals(invocation.getArgument(1))) {
                started.countDown();
                release.await(5, TimeUnit.SECONDS);
            }
            return invocation.<Predicate<String>>getArgument(4).test("답");
        });
        Screen slow = ask(ME, null, "느린 질문");
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();

        assertRejected(ME, null, ChatErrorCode.CHAT_ANSWER_IN_PROGRESS);
        assertThat(usedToday(ME)).isEqualTo(1);
        assertThat(await(ask(OTHER, null, "다른 회원")).error).isNull();

        release.countDown();
        assertThat(await(slow).error).isNull();
        assertThat(await(ask(ME, null, "이제 가능")).error).isNull();
    }

    @Test
    @DisplayName("동시에 만드는 답변이 가득 차 시작하지 못하면 CHAT_BUSY이고, AI를 부르지 않았으므로 회원·서버 전체 수를 모두 돌려준다")
    void 답변_자리_없음() throws Exception {
        int full = ChatAnswerServiceImpl.MAX_CONCURRENT_ANSWERS;
        CountDownLatch started = new CountDownLatch(full);
        CountDownLatch release = new CountDownLatch(1);
        generates(invocation -> {
            started.countDown();
            release.await(5, TimeUnit.SECONDS);
            return invocation.<Predicate<String>>getArgument(4).test("답");
        });
        List<Screen> running = new ArrayList<>();
        for (long userId = 100; userId < 100 + full; userId++) {
            running.add(ask(userId, null, "질문"));
        }
        assertThat(started.await(5, TimeUnit.SECONDS)).as("답변 %d개가 모두 시작됨", full).isTrue();

        try {
            assertRejected(ME, null, ChatErrorCode.CHAT_BUSY);

            assertThat(usedGlobalToday()).isEqualTo(full);
            assertThat(usedToday(ME)).isZero();
            assertThat(quota().isLocked(ME)).isFalse();
        } finally {
            release.countDown();
            for (Screen screen : running) {
                await(screen);
            }
        }
    }

    @Test
    @DisplayName("하루 질문 수를 다 쓰면 CHAT_DAILY_LIMIT_EXCEEDED이고, 잠금은 남지 않는다")
    void 하루_제한() throws Exception {
        await(ask(ME, null, "1"));
        await(ask(ME, null, "2"));

        assertRejected(ME, null, ChatErrorCode.CHAT_DAILY_LIMIT_EXCEEDED);
        assertThat(usedToday(ME)).isEqualTo(2);
        assertThat(quota().isLocked(ME)).isFalse();
        assertThat(chatAnswerService.getQuota(ME)).isEqualTo(new ChatQuotaResponse(true, 2, 0));
        assertThat(chatAnswerService.getQuota(OTHER)).isEqualTo(new ChatQuotaResponse(true, 2, 2));
    }

    @Test
    @DisplayName("AI 오류로 답하지 못하면 회원 질문 수를 돌려주고 아무것도 저장하지 않는다. 서버 전체 호출 수는 Flash Lite를 이미 불러서 돌려주지 않는다")
    void AI_오류() throws Exception {
        generates(invocation -> {
            invocation.<Predicate<String>>getArgument(4).test("중간까지");
            throw new BusinessException(ChatErrorCode.CHAT_RATE_LIMITED);
        });
        assertThat(await(ask(ME, null, "질문")).error).isEqualTo(ChatErrorCode.CHAT_RATE_LIMITED);

        generates(invocation -> {
            throw new IllegalStateException("예상하지 못한 오류");
        });
        assertThat(await(ask(ME, null, "질문")).error).isEqualTo(ChatErrorCode.CHAT_ANSWER_FAILED);

        answers(" ");
        assertThat(await(ask(ME, null, "질문")).error).isEqualTo(ChatErrorCode.CHAT_ANSWER_FAILED);

        assertThat(usedToday(ME)).isZero();
        assertThat(usedGlobalToday()).isEqualTo(3);
        assertThat(quota().isLocked(ME)).isFalse();
        assertThat(count("chat_conversations")).isZero();
        assertThat(count("chat_messages")).isZero();
    }

    @Test
    @DisplayName("서버 전체 하루 호출 수를 다 쓰면 CHAT_SERVICE_LIMIT_EXCEEDED로 시작하지 않고, 회원 질문 수는 돌려주며 잠금도 남지 않는다")
    void 서버_전체_제한() throws Exception {
        quota().useGlobal(LocalDate.now(ZoneId.of("America/Los_Angeles")), 25, 24);
        assertThat(await(ask(OTHER, null, "마지막 질문")).error).isNull();
        assertThat(usedGlobalToday()).isEqualTo(25);

        assertRejected(ME, null, ChatErrorCode.CHAT_SERVICE_LIMIT_EXCEEDED);

        assertThat(usedGlobalToday()).isEqualTo(25);
        assertThat(usedToday(ME)).isZero();
        assertThat(quota().isLocked(ME)).isFalse();
        verify(answerGenerator, times(1)).streamAnswer(anyList(), anyString(), anyList(), any(), any());
    }

    @Test
    @DisplayName("다른 기능(AI 판단 보조)도 서버 전체 하루 호출 수를 함께 쓴다: 한도 안에서만 미리 쓰고, 돌려주면 다시 쓸 수 있다")
    void 다른_기능과_전체_호출_수_공유() {
        quota().useGlobal(LocalDate.now(ZoneId.of("America/Los_Angeles")), 25, 24);

        assertThat(chatAnswerService.reserveServiceCalls(1)).isTrue();
        assertThat(chatAnswerService.reserveServiceCalls(1)).isFalse();
        assertThat(usedGlobalToday()).isEqualTo(25);

        chatAnswerService.refundServiceCalls(1);
        assertThat(usedGlobalToday()).isEqualTo(24);
        assertThat(chatAnswerService.reserveServiceCalls(1)).isTrue();
    }

    @Test
    @DisplayName("질문 임베딩이 실패해도 화면에는 CHAT_* 코드로 알린다: 429는 CHAT_RATE_LIMITED, 나머지는 CHAT_ANSWER_FAILED")
    void 임베딩_오류() throws Exception {
        doThrow(new BusinessException(EmbeddingErrorCode.EMBEDDING_RATE_LIMITED))
                .when(embeddingService).search(anyString(), anyString(), anyInt());
        assertThat(await(ask(ME, null, "질문")).error).isEqualTo(ChatErrorCode.CHAT_RATE_LIMITED);

        doThrow(new BusinessException(EmbeddingErrorCode.EMBEDDING_FAILED))
                .when(embeddingService).search(anyString(), anyString(), anyInt());
        assertThat(await(ask(ME, null, "질문")).error).isEqualTo(ChatErrorCode.CHAT_ANSWER_FAILED);

        assertThat(usedToday(ME)).isZero();
        // Flash Lite를 부르기 전에 끝났으므로 서버 전체 호출 수도 돌려준다(#164 리뷰)
        assertThat(usedGlobalToday()).isZero();
    }

    @Test
    @DisplayName("서버 전체 호출 수는 새 질문 1, 이어지는 질문 2(다시 쓰기 + 답변)로 센다")
    void 서버_전체_호출_수() throws Exception {
        Long conversationId = await(ask(ME, null, "럭키비키 뜻이 뭐야?")).result.conversationId();
        assertThat(usedGlobalToday()).isEqualTo(1);

        when(answerGenerator.rewriteQuestion(anyList(), anyString())).thenReturn("럭키비키 유래");
        assertThat(await(ask(ME, conversationId, "그거 어디서 나왔어?")).error).isNull();

        assertThat(usedGlobalToday()).isEqualTo(3);
    }

    @Test
    @DisplayName("이어지는 질문에서 다시 쓰기만 부르고 임베딩이 실패하면 서버 전체 호출 수는 부른 1번만 남긴다")
    void 다시_쓰기_뒤_실패() throws Exception {
        Long conversationId = await(ask(ME, null, "첫 질문")).result.conversationId();
        when(answerGenerator.rewriteQuestion(anyList(), anyString())).thenReturn("다시 쓴 질문");
        doThrow(new BusinessException(EmbeddingErrorCode.EMBEDDING_FAILED))
                .when(embeddingService).search(anyString(), eq("다시 쓴 질문"), anyInt());

        assertThat(await(ask(ME, conversationId, "이어지는 질문")).error).isEqualTo(ChatErrorCode.CHAT_ANSWER_FAILED);

        assertThat(usedGlobalToday()).isEqualTo(2);
    }

    @Test
    @DisplayName("남은 호출이 1번이면 이어지는 질문(2번)은 CHAT_SERVICE_LIMIT_EXCEEDED이고 하나도 쓰지 않는다. 새 질문은 받는다")
    void 남은_호출_부족() throws Exception {
        Long conversationId = await(ask(ME, null, "첫 질문")).result.conversationId();
        quota().useGlobal(LocalDate.now(ZoneId.of("America/Los_Angeles")), 25, 23);
        assertThat(usedGlobalToday()).isEqualTo(24);

        assertRejected(ME, conversationId, ChatErrorCode.CHAT_SERVICE_LIMIT_EXCEEDED);
        assertThat(usedGlobalToday()).isEqualTo(24);
        assertThat(usedToday(ME)).isEqualTo(1);

        assertThat(await(ask(OTHER, null, "새 질문")).error).isNull();
        assertThat(usedGlobalToday()).isEqualTo(25);
    }

    @Test
    @DisplayName("안전 정책으로 막힌 답변은 질문 수를 돌려주지 않는다")
    void 막힌_답변() throws Exception {
        generates(invocation -> {
            throw new BusinessException(ChatErrorCode.CHAT_ANSWER_BLOCKED);
        });

        assertThat(await(ask(ME, null, "질문")).error).isEqualTo(ChatErrorCode.CHAT_ANSWER_BLOCKED);
        assertThat(usedToday(ME)).isEqualTo(1);
    }

    @Test
    @DisplayName("회원이 중간에 끊으면 답변을 멈추고 저장하지 않는다. 질문 수는 돌려주지 않고 잠금은 푼다")
    void 중간에_끊음() throws Exception {
        Screen screen = new Screen();
        screen.connected = false;
        chatAnswerService.ask(new AskQuestionCommand(ME, null, "질문", null), screen);
        awaitUnlocked(ME);

        assertThat(screen.parts).hasSize(1);
        assertThat(screen.result).isNull();
        assertThat(screen.error).isNull();
        assertThat(count("chat_conversations")).isZero();
        assertThat(usedToday(ME)).isEqualTo(1);
    }

    @Test
    @DisplayName("답변을 다 만들기 전에 정지하면 CHAT_ANSWER_CANCELED이고 저장하지 않는다. 질문 수는 돌려주지 않고 잠금은 푼다")
    void 정지() throws Exception {
        generates(invocation -> {
            Predicate<String> onDelta = invocation.getArgument(4);
            onDelta.test("거의 끝난 답변");
            assertThat(chatAnswerService.cancel(ME, requestId).canceled()).isTrue();
            return true;
        });

        Screen screen = await(ask(ME, null, "질문"));

        assertThat(screen.error).isEqualTo(ChatErrorCode.CHAT_ANSWER_CANCELED);
        assertThat(count("chat_conversations") + count("chat_messages")).isZero();
        assertThat(usedToday(ME)).isEqualTo(1);
        assertThat(quota().isLocked(ME)).isFalse();

        answers("다시 물은 답변");
        assertThat(await(ask(ME, null, "질문")).error).isNull();
        assertThat(count("chat_messages")).isEqualTo(2);
    }

    @Test
    @DisplayName("문서를 찾는 중에 정지하면 답변 생성 AI를 부르지 않는다")
    void 답변_전_정지() throws Exception {
        when(memeSourceService.getSources(anyList())).thenAnswer(invocation -> {
            chatAnswerService.cancel(ME, requestId);
            return List.of(LUCKY);
        });

        assertThat(await(ask(ME, null, "질문")).error).isEqualTo(ChatErrorCode.CHAT_ANSWER_CANCELED);

        verify(answerGenerator, never()).streamAnswer(anyList(), anyString(), anyList(), any(), any());
        assertThat(quota().isLocked(ME)).isFalse();
        assertThat(usedGlobalToday()).isZero();
    }

    @Test
    @DisplayName("정지가 질문보다 먼저 오면 CHAT_ANSWER_CANCELED로 시작하지 않는다. 질문 수를 쓰지 않고 AI를 부르지 않으며 잠금도 남지 않는다")
    void 질문보다_먼저_온_정지() throws Exception {
        Long conversationId = await(ask(ME, null, "첫 질문")).result.conversationId();
        String stopped = newRequestId();
        assertThat(chatAnswerService.cancel(ME, stopped).canceled()).isTrue();

        assertThatThrownBy(() -> ask(ME, conversationId, "이어지는 질문", stopped)).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(ChatErrorCode.CHAT_ANSWER_CANCELED);

        verify(answerGenerator, never()).rewriteQuestion(anyList(), anyString());
        verify(embeddingService, never()).search(anyString(), eq("이어지는 질문"), anyInt());
        assertThat(usedToday(ME)).isEqualTo(1);
        assertThat(quota().isLocked(ME)).isFalse();
        assertThat(count("chat_messages")).isEqualTo(2);
    }

    @Test
    @DisplayName("정지 기록을 확인할 수 없으면(Redis 오류) 다 만든 답변을 그대로 저장한다")
    void 정지_확인_실패() throws Exception {
        cancels().fail(true);

        assertThat(await(ask(ME, null, "질문")).error).isNull();
        assertThat(count("chat_messages")).isEqualTo(2);
    }

    @Test
    @DisplayName("저장한 답변은 정지할 수 없다(canceled=false). 다른 회원의 취소는 내 답변에 영향이 없다")
    void 늦은_정지() throws Exception {
        generates(invocation -> {
            chatAnswerService.cancel(OTHER, requestId);
            return invocation.<Predicate<String>>getArgument(4).test("답변");
        });

        Screen screen = await(ask(ME, null, "질문"));

        assertThat(screen.error).isNull();
        assertThat(chatAnswerService.cancel(ME, requestId).canceled()).isFalse();
        assertThat(count("chat_messages")).isEqualTo(2);
    }

    @Test
    @DisplayName("답변을 만드는 중에 대화를 지우면 CHAT_CONVERSATION_NOT_FOUND이고, 대화 없는 메시지가 남지 않는다")
    void 만드는_중에_대화_삭제() throws Exception {
        Long conversationId = await(ask(ME, null, "첫 질문")).result.conversationId();
        generates(invocation -> {
            chatService.deleteConversation(ME, conversationId);
            return invocation.<Predicate<String>>getArgument(4).test("늦은 답변");
        });

        assertThat(await(ask(ME, conversationId, "다음 질문")).error).isEqualTo(ChatErrorCode.CHAT_CONVERSATION_NOT_FOUND);

        assertThat(count("chat_conversations")).isZero();
        assertThat(count("chat_messages")).isZero();
        assertThat(count("chat_message_sources")).isZero();
    }

    @Test
    @DisplayName("AI가 꺼져 있거나 남의 대화·없는 대화면 시작하지 않고, 질문 수도 쓰지 않는다")
    void 시작_불가() throws Exception {
        Long mine = await(ask(ME, null, "내 질문")).result.conversationId();

        assertRejected(OTHER, mine, ChatErrorCode.CHAT_CONVERSATION_NOT_FOUND);
        assertRejected(OTHER, -1L, ChatErrorCode.CHAT_CONVERSATION_NOT_FOUND);
        when(embeddingService.isEnabled()).thenReturn(false);
        assertRejected(OTHER, null, ChatErrorCode.CHAT_DISABLED);
        assertThat(chatAnswerService.getQuota(OTHER)).isEqualTo(new ChatQuotaResponse(false, 2, 2));

        assertThat(usedToday(OTHER)).isZero();
        assertThat(quota().isLocked(OTHER)).isFalse();
    }
}
