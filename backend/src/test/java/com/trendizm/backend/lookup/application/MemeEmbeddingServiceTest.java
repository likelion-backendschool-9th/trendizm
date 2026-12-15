package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.trendizm.backend.embedding.application.dto.command.SaveEmbeddingCommand;
import com.trendizm.backend.embedding.application.port.EmbeddingService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.lookup.application.dto.AdminLookupEmbeddingsBackfillResponse;
import com.trendizm.backend.lookup.application.event.MemeOpinionsChangedEvent;
import com.trendizm.backend.lookup.application.event.MemeVisibilityChangedEvent;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeEmbeddingService;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.lookup.application.port.in.MemeEmbeddingServiceImpl;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * embedding(다른 도메인)은 in 포트를 mock으로 바꿔 lookup이 무엇을 넘기는지만 본다(Gemini를 부르지 않는다).
 * refresh·backfill은 트랜잭션 밖에서 돌아 테스트 트랜잭션 안의 커밋 전 데이터를 볼 수 없고, 이벤트는 커밋 뒤에 처리된다.
 * 그래서 클래스에 @Transactional을 붙이지 않고 데이터를 실제로 저장한 뒤, 테스트가 끝나면 테이블을 비운다.
 */
@SpringBootTest
@RecordApplicationEvents
@Sql(statements = {"DELETE FROM meme_interpretations", "DELETE FROM memes"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class MemeEmbeddingServiceTest {

    @Autowired
    private MemeEmbeddingService memeEmbeddingService;

    /** 이벤트 처리가 끝나기를 기다릴 때(isIdle)만 쓴다 */
    @Autowired
    private MemeEmbeddingServiceImpl memeEmbeddingServiceImpl;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private MemeModerationService moderationService;

    @Autowired
    private MemeRepository memeRepository;

    @Autowired
    private MemeInterpretationRepository interpretationRepository;

    @Autowired
    private ApplicationEvents events;

    @MockitoBean
    private EmbeddingService embeddingService;

    private Meme lucky;

    @BeforeEach
    void setUp() {
        when(embeddingService.isEnabled()).thenReturn(true);
        lucky = memeRepository.save(Meme.create("럭키비키", 1L, "https://youtu.be/lucky01", " 원영적 사고 모음 "));
    }

    private MemeInterpretation opinion(Meme meme, String meaning, String content, int agree) {
        MemeInterpretation saved = interpretationRepository.save(
                MemeInterpretation.create(meme.getId(), 2L, meaning, content));
        transactionTemplate.executeWithoutResult(status -> interpretationRepository.addVoteCounts(saved.getId(), agree, 0));
        return saved;
    }

    /** 이벤트를 트랜잭션 안에서 발행하고 커밋한 뒤, 임베딩 스레드가 일을 다 끝낼 때까지 기다린다(최대 5초) */
    private void publishAndAwait(Object event) {
        publish(event);
        awaitIdle();
    }

    /** 이벤트를 트랜잭션 안에서 발행하고 커밋한다. 처리는 기다리지 않는다 */
    private void publish(Object event) {
        transactionTemplate.executeWithoutResult(status -> eventPublisher.publishEvent(event));
    }

    private void awaitIdle() {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (!memeEmbeddingServiceImpl.isIdle()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("임베딩 작업이 5초 안에 끝나지 않음");
            }
            Thread.onSpinWait();
        }
    }

    private void hide(Meme meme) {
        meme.hide();
        memeRepository.save(meme);
    }

    private SaveEmbeddingCommand savedCommand() {
        ArgumentCaptor<SaveEmbeddingCommand> captor = ArgumentCaptor.forClass(SaveEmbeddingCommand.class);
        verify(embeddingService).save(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("임베딩 텍스트는 단어 + 제목 + 신뢰도 상위 공개 의견 3개(뜻: 설명)이고, 숨긴 의견은 빠진다")
    void 임베딩_텍스트() {
        opinion(lucky, "긍정적으로 생각하기", "안 좋은 일도 좋게 보는 말", 9);
        opinion(lucky, "운이 좋다", "럭키에서 왔다", 5);
        opinion(lucky, "아이돌 말투", "원영이 쓴 말", 3);
        opinion(lucky, "네 번째", "신뢰도가 낮아 빠짐", 1);
        MemeInterpretation hidden = opinion(lucky, "숨긴 의견", "신뢰도는 높지만 숨김", 50);
        hidden = interpretationRepository.findById(hidden.getId()).orElseThrow();
        hidden.hide();
        interpretationRepository.save(hidden);

        publishAndAwait(new MemeOpinionsChangedEvent(lucky.getId()));

        SaveEmbeddingCommand command = savedCommand();
        assertThat(command.target()).isEqualTo(Meme.TABLE_NAME);
        assertThat(command.targetId()).isEqualTo(lucky.getId());
        assertThat(command.text()).isEqualTo("""
                단어: 럭키비키
                제목: 원영적 사고 모음
                의견:
                - 긍정적으로 생각하기: 안 좋은 일도 좋게 보는 말
                - 운이 좋다: 럭키에서 왔다
                - 아이돌 말투: 원영이 쓴 말""");
    }

    @Test
    @DisplayName("의견은 신뢰도 상위 3개를 id 순으로 적어서, 투표로 순위만 바뀌면 임베딩 글이 그대로다(Gemini를 다시 부르지 않게)")
    void 순위만_바뀌면_글은_그대로() {
        MemeInterpretation first = opinion(lucky, "첫 의견", "먼저 씀", 1);
        opinion(lucky, "둘째 의견", "다음에 씀", 5);
        opinion(lucky, "셋째 의견", "마지막에 씀", 3);

        publishAndAwait(new MemeOpinionsChangedEvent(lucky.getId()));
        transactionTemplate.executeWithoutResult(status -> interpretationRepository.addVoteCounts(first.getId(), 10, 0));
        publishAndAwait(new MemeOpinionsChangedEvent(lucky.getId()));

        ArgumentCaptor<SaveEmbeddingCommand> captor = ArgumentCaptor.forClass(SaveEmbeddingCommand.class);
        verify(embeddingService, times(2)).save(captor.capture());
        String expected = """
                단어: 럭키비키
                제목: 원영적 사고 모음
                의견:
                - 첫 의견: 먼저 씀
                - 둘째 의견: 다음에 씀
                - 셋째 의견: 마지막에 씀""";
        assertThat(captor.getAllValues()).extracting(SaveEmbeddingCommand::text).containsExactly(expected, expected);
    }

    @Test
    @DisplayName("같은 문서의 이벤트 작업이 이미 기다리고 있으면 새로 넣지 않는다. 처리 중에 온 변경은 한 번 더 처리한다")
    void 같은_문서_작업은_하나만_대기() throws InterruptedException {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger saves = new AtomicInteger();
        doAnswer(invocation -> {
            saves.incrementAndGet();
            started.countDown();
            release.await(5, TimeUnit.SECONDS);
            return null;
        }).when(embeddingService).save(any());

        publish(new MemeOpinionsChangedEvent(lucky.getId()));
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        // 첫 작업이 처리 중(Gemini 호출 중)일 때 같은 문서 변경이 세 번 더 온다
        publish(new MemeOpinionsChangedEvent(lucky.getId()));
        publish(new MemeOpinionsChangedEvent(lucky.getId()));
        publish(new MemeOpinionsChangedEvent(lucky.getId()));
        release.countDown();
        awaitIdle();

        assertThat(saves).hasValue(2);
    }

    @Test
    @DisplayName("숨긴 문서와 없는 문서는 임베딩을 지운다")
    void 숨김_문서는_삭제() {
        hide(lucky);

        publishAndAwait(new MemeVisibilityChangedEvent(lucky.getId()));
        publishAndAwait(new MemeVisibilityChangedEvent(-1L));

        verify(embeddingService).delete(Meme.TABLE_NAME, lucky.getId());
        verify(embeddingService).delete(Meme.TABLE_NAME, -1L);
        verify(embeddingService, never()).save(any());
    }

    @Test
    @DisplayName("AI 기능이 꺼져 있어도 숨긴 문서와 없는 문서는 임베딩을 지우고, 공개 문서는 저장하지 않는다")
    void 꺼져_있어도_삭제() {
        when(embeddingService.isEnabled()).thenReturn(false);
        Meme hidden = memeRepository.save(Meme.create("숨김", 1L, "https://youtu.be/hidden", null));
        hide(hidden);

        // 숨김 이벤트는 AI 기능이 꺼져 있어도 refresh까지 가므로, 공개 문서에서 저장 직전의 스위치 확인도 볼 수 있다
        publishAndAwait(new MemeVisibilityChangedEvent(hidden.getId()));
        publishAndAwait(new MemeVisibilityChangedEvent(-1L));
        publishAndAwait(new MemeVisibilityChangedEvent(lucky.getId()));

        verify(embeddingService).delete(Meme.TABLE_NAME, hidden.getId());
        verify(embeddingService).delete(Meme.TABLE_NAME, -1L);
        verify(embeddingService, never()).delete(Meme.TABLE_NAME, lucky.getId());
        verify(embeddingService, never()).save(any());
    }

    @Test
    @DisplayName("의견 이벤트는 커밋 뒤 임베딩 스레드에서 문서 임베딩을 저장한다")
    void 의견_이벤트() {
        opinion(lucky, "긍정적으로 생각하기", "안 좋은 일도 좋게 보는 말", 1);

        publishAndAwait(new MemeOpinionsChangedEvent(lucky.getId()));

        assertThat(savedCommand().targetId()).isEqualTo(lucky.getId());
    }

    @Test
    @DisplayName("AI 기능이 꺼져 있으면 의견 이벤트는 문서를 읽지 않고 끝난다(숨긴 문서여도 지우지 않는다)")
    void 꺼져_있으면_의견_이벤트_무시() {
        when(embeddingService.isEnabled()).thenReturn(false);
        hide(lucky);

        publishAndAwait(new MemeOpinionsChangedEvent(lucky.getId()));

        verify(embeddingService, never()).delete(any(), any());
        verify(embeddingService, never()).save(any());
    }

    @Test
    @DisplayName("숨김 이벤트는 AI 기능이 꺼져 있어도 커밋 뒤 임베딩 스레드에서 임베딩을 지운다")
    void 꺼져_있어도_숨김_이벤트_처리() {
        when(embeddingService.isEnabled()).thenReturn(false);
        hide(lucky);

        publishAndAwait(new MemeVisibilityChangedEvent(lucky.getId()));

        verify(embeddingService).delete(Meme.TABLE_NAME, lucky.getId());
        verify(embeddingService, never()).save(any());
    }

    @Test
    @DisplayName("채우기는 afterId 다음의 공개·경고 문서를 id 순으로 limit개씩 처리하고, 끝까지 하면 nextAfterId가 null이다")
    void 채우기() {
        Meme warned = Meme.create("갓생", 1L, "https://youtu.be/godlife", null);
        warned.warn();
        warned = memeRepository.save(warned);
        Meme hidden = Meme.create("숨김", 1L, "https://youtu.be/hidden", null);
        hidden.hide();
        memeRepository.save(hidden);
        Meme last = memeRepository.save(Meme.create("킹받네", 1L, "https://youtu.be/kingbad", null));
        Long start = lucky.getId() - 1;

        AdminLookupEmbeddingsBackfillResponse first = memeEmbeddingService.backfill(start, 2);
        AdminLookupEmbeddingsBackfillResponse second = memeEmbeddingService.backfill(first.nextAfterId(), 2);

        assertThat(first).isEqualTo(new AdminLookupEmbeddingsBackfillResponse(2, warned.getId()));
        assertThat(second).isEqualTo(new AdminLookupEmbeddingsBackfillResponse(1, null));
        ArgumentCaptor<SaveEmbeddingCommand> captor = ArgumentCaptor.forClass(SaveEmbeddingCommand.class);
        verify(embeddingService, org.mockito.Mockito.times(3)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(SaveEmbeddingCommand::targetId)
                .containsExactly(lucky.getId(), warned.getId(), last.getId());
    }

    @Test
    @DisplayName("채우기는 이벤트와 같은 임베딩 전용 스레드에서 처리해 같은 문서를 동시에 다루지 않는다")
    void 채우기는_전용_스레드() {
        hide(memeRepository.save(Meme.create("숨김", 1L, "https://youtu.be/hidden", null)));
        List<String> threads = new CopyOnWriteArrayList<>();
        doAnswer(invocation -> threads.add(Thread.currentThread().getName())).when(embeddingService).save(any());

        memeEmbeddingService.backfill(lucky.getId() - 1, 10);

        assertThat(threads).hasSize(1).allMatch(name -> name.startsWith("meme-embedding-"));
    }

    @Test
    @DisplayName("AI 기능이 꺼져 있으면 채우기는 MEME_EMBEDDING_DISABLED이고 아무것도 하지 않는다")
    void 꺼져_있으면_채우기_불가() {
        when(embeddingService.isEnabled()).thenReturn(false);

        assertThatThrownBy(() -> memeEmbeddingService.backfill(0L, 10))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(MemeErrorCode.MEME_EMBEDDING_DISABLED);
        verify(embeddingService, never()).save(any());
    }

    @Test
    @DisplayName("관리자가 문서를 숨기거나 풀어 상태가 실제로 바뀔 때만 MemeVisibilityChangedEvent를 발행한다")
    @Transactional  // 발행만 본다. 롤백되므로 커밋 뒤 처리(신고 정리·알림·임베딩)는 일어나지 않는다
    void 숨김_변경_이벤트() {
        moderationService.changeMemeVisibility(lucky.getId(), true, "hate");
        moderationService.changeMemeVisibility(lucky.getId(), true, "hate");
        moderationService.changeMemeVisibility(lucky.getId(), false, null);
        moderationService.changeMemeVisibility(lucky.getId(), false, null);

        List<MemeVisibilityChangedEvent> published = events.stream(MemeVisibilityChangedEvent.class).toList();
        assertThat(published).containsExactly(
                new MemeVisibilityChangedEvent(lucky.getId()), new MemeVisibilityChangedEvent(lucky.getId()));
    }
}
