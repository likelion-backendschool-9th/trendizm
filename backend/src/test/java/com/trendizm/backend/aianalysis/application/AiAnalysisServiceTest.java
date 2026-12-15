package com.trendizm.backend.aianalysis.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.trendizm.backend.aianalysis.application.dto.AdminMemesAiBackfillResponse;
import com.trendizm.backend.aianalysis.application.exception.AiAnalysisErrorCode;
import com.trendizm.backend.aianalysis.application.port.AiAnalysisService;
import com.trendizm.backend.aianalysis.application.port.in.AiAnalysisServiceImpl;
import com.trendizm.backend.aianalysis.application.port.out.AiAnalysisRepository;
import com.trendizm.backend.aianalysis.application.port.out.external.AnalysisGenerator;
import com.trendizm.backend.aianalysis.application.port.out.external.AnalysisVerdict;
import com.trendizm.backend.aianalysis.domain.entity.AiAnalysis;
import com.trendizm.backend.aianalysis.domain.enums.AiAnalysisReason;
import com.trendizm.backend.aianalysis.domain.enums.AiAnalysisStatus;
import com.trendizm.backend.aianalysis.support.InMemoryAnalysisQuotaStore;
import com.trendizm.backend.chat.application.port.ChatAnswerService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.lookup.application.event.MemeDeletedEvent;
import com.trendizm.backend.lookup.application.event.MemeOpinionsChangedEvent;
import com.trendizm.backend.lookup.application.port.MemeTextService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * AI 판단 보조(#60 4번). 생성 AI·검토할 글(lookup)·서버 전체 호출 수(chat)는 mock으로 바꾸고, 하루 몫은 메모리로 센다.
 * 검토는 전용 스레드에서 트랜잭션 없이 돌아 테스트 트랜잭션 안의 데이터를 볼 수 없어서, 클래스에 @Transactional을 붙이지 않고
 * 테스트가 끝나면 테이블을 비운다. 하루 몫은 3번으로 줄여 확인한다
 */
@SpringBootTest
@TestPropertySource(properties = "trendizm.ai-analysis.daily-limit=3")
@Sql(statements = "DELETE FROM ai_analyses", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class AiAnalysisServiceTest {

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        InMemoryAnalysisQuotaStore inMemoryAnalysisQuotaStore() {
            return new InMemoryAnalysisQuotaStore();
        }
    }

    @Autowired private AiAnalysisService aiAnalysisService;
    /** 처리가 끝나기를 기다릴 때(isIdle)만 쓴다 */
    @Autowired private AiAnalysisServiceImpl aiAnalysisServiceImpl;
    @Autowired private AiAnalysisRepository analysisRepository;
    @Autowired private InMemoryAnalysisQuotaStore quota;
    @Autowired private ApplicationEventPublisher eventPublisher;
    @Autowired private TransactionTemplate transactionTemplate;

    @MockitoBean private AnalysisGenerator generator;
    @MockitoBean private MemeTextService memeTextService;
    @MockitoBean private ChatAnswerService chatAnswerService;

    /** 문서 id → 검토할 글. 없으면 숨기거나 지운 문서 */
    private final Map<Long, String> texts = new ConcurrentHashMap<>();

    @BeforeEach
    void setUp() {
        quota.clear();
        when(generator.isEnabled()).thenReturn(true);
        when(generator.model()).thenReturn("flash-lite");
        when(generator.analyze(anyString())).thenReturn(new AnalysisVerdict(false, null, null, null));
        when(chatAnswerService.reserveServiceCalls(1)).thenReturn(true);
        when(memeTextService.getText(anyLong()))
                .thenAnswer(invocation -> Optional.ofNullable(texts.get(invocation.<Long>getArgument(0))));
    }

    /** 의견이 바뀌었다(커밋 뒤에 처리되도록 트랜잭션 안에서 낸다). 검토가 끝날 때까지 기다린다 */
    private void opinionsChanged(Long... memeIds) {
        transactionTemplate.executeWithoutResult(status -> {
            for (Long id : memeIds) {
                eventPublisher.publishEvent(new MemeOpinionsChangedEvent(id));
            }
        });
        awaitIdle();
    }

    private void awaitIdle() {
        long deadline = System.currentTimeMillis() + 5_000;
        while (!aiAnalysisServiceImpl.isIdle() && System.currentTimeMillis() < deadline) {
            Thread.onSpinWait();
        }
        assertThat(aiAnalysisServiceImpl.isIdle()).isTrue();
    }

    private AiAnalysis result(Long memeId) {
        return analysisRepository.findByTargetAndTargetId(AiAnalysis.MEMES, memeId).orElseThrow();
    }

    private void flag(String text, String reason, String explanation) {
        when(generator.analyze(text)).thenReturn(new AnalysisVerdict(true, reason, explanation, "[]"));
    }

    @Test
    @DisplayName("의견이 바뀌면 검토해 결과를 남긴다. 표시된 문서는 'AI 확인 필요'에 들어간다")
    void 검토_결과() {
        texts.put(1L, "단어: 억까");
        texts.put(2L, "단어: 럭키비키");
        flag("단어: 억까", "hate", "특정 집단 비하");

        opinionsChanged(1L, 2L);

        AiAnalysis flagged = result(1L);
        assertThat(flagged.getStatus()).isEqualTo(AiAnalysisStatus.DONE);
        assertThat(flagged.getReason()).isEqualTo(AiAnalysisReason.HATE);
        assertThat(flagged.getExplanation()).isEqualTo("특정 집단 비하");
        assertThat(flagged.getModel()).isEqualTo("flash-lite");
        assertThat(result(2L).isFlagged()).isFalse();
        assertThat(aiAnalysisService.getMemeIdsToCheck()).containsExactly(1L);
        assertThat(aiAnalysisService.getMemeIdsToCheck()).hasSize(1);
        assertThat(aiAnalysisService.getMemeResults(List.of(1L, 2L, 3L))).containsOnlyKeys(1L, 2L)
                .hasEntrySatisfying(1L, response -> {
                    assertThat(response.needsCheck()).isTrue();
                    assertThat(response.reason()).isEqualTo("hate");
                    assertThat(response.reasonLabel()).isEqualTo("혐오·비하");
                });
    }

    @Test
    @DisplayName("글이 같으면 다시 부르지 않는다. 관리자가 확인한 뒤 글이 바뀌어 다시 표시되면 확인을 비운다")
    void 같은_글과_다시_표시() {
        texts.put(1L, "글1");
        flag("글1", "ad", "광고");
        opinionsChanged(1L);
        opinionsChanged(1L);
        verify(generator, times(1)).analyze("글1");

        aiAnalysisService.checkMeme(1L, 7L);
        assertThat(result(1L).getCheckedBy()).isEqualTo(7L);
        assertThat(aiAnalysisService.getMemeIdsToCheck()).isEmpty();

        texts.put(1L, "글2");
        flag("글2", "ad", "또 광고");
        opinionsChanged(1L);
        assertThat(result(1L).needsCheck()).isTrue();
        assertThat(result(1L).getCheckedBy()).isNull();
    }

    @Test
    @DisplayName("숨기거나 지운 문서(글 없음)는 건너뛰고, AI 기능이 꺼져 있으면 행도 만들지 않는다")
    void 건너뛰기() {
        opinionsChanged(9L);
        texts.put(1L, "글");
        when(generator.isEnabled()).thenReturn(false);
        opinionsChanged(1L);

        assertThat(analysisRepository.findByTargetAndTargetId(AiAnalysis.MEMES, 9L)).isEmpty();
        assertThat(analysisRepository.findByTargetAndTargetId(AiAnalysis.MEMES, 1L)).isEmpty();
        verify(generator, never()).analyze(anyString());
        assertThatThrownBy(() -> aiAnalysisService.backfillMemes(0L, 10))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(AiAnalysisErrorCode.AI_ANALYSIS_DISABLED);
    }

    @Test
    @DisplayName("하루 몫(3번)을 넘으면 대기로 남기고, 서버 전체 호출 수를 다 썼으면 검토 몫을 돌려준다. 다음 날 다시 하기로 마친다")
    void 하루_몫() {
        for (long id = 1; id <= 5; id++) {
            texts.put(id, "글" + id);
        }
        opinionsChanged(1L, 2L, 3L, 4L, 5L);

        verify(generator, times(3)).analyze(anyString());
        assertThat(List.of(4L, 5L)).allSatisfy(id -> assertThat(result(id).getStatus()).isEqualTo(AiAnalysisStatus.PENDING));

        // 다음 날: 서버 전체 호출 수가 다 찼으면 검토 몫을 쓰지 않는다
        quota.clear();
        when(chatAnswerService.reserveServiceCalls(1)).thenReturn(false);
        aiAnalysisService.retryPending();
        awaitIdle();
        assertThat(quota.used()).isZero();
        assertThat(result(4L).getStatus()).isEqualTo(AiAnalysisStatus.PENDING);

        when(chatAnswerService.reserveServiceCalls(1)).thenReturn(true);
        assertThat(aiAnalysisService.retryPending()).isEqualTo(2);
        awaitIdle();
        assertThat(List.of(4L, 5L)).allSatisfy(id -> assertThat(result(id).getStatus()).isEqualTo(AiAnalysisStatus.DONE));
    }

    @Test
    @DisplayName("한도 초과(429)면 대기, 그 밖의 실패면 FAILED로 남기고 다시 하기 대상이 된다")
    void 실패() {
        texts.put(1L, "한도");
        texts.put(2L, "실패");
        when(generator.analyze("한도")).thenThrow(new BusinessException(AiAnalysisErrorCode.AI_ANALYSIS_RATE_LIMITED));
        when(generator.analyze("실패")).thenThrow(new BusinessException(AiAnalysisErrorCode.AI_ANALYSIS_FAILED));

        opinionsChanged(1L, 2L);

        assertThat(result(1L).getStatus()).isEqualTo(AiAnalysisStatus.PENDING);
        assertThat(result(2L).getStatus()).isEqualTo(AiAnalysisStatus.FAILED);
        quota.clear();
        assertThat(aiAnalysisService.retryPending()).isEqualTo(2);
        awaitIdle();
    }

    @Test
    @DisplayName("숨기거나 지운 문서(글 없음)의 대기·실패 행은 다시 하기 때 지워 앞자리를 막지 않는다. 검토를 마친 행은 남긴다")
    void 글_없는_대기_행_정리() {
        for (long id = 1; id <= 4; id++) {
            texts.put(id, "글" + id);
        }
        opinionsChanged(1L, 2L, 3L, 4L);
        assertThat(result(4L).getStatus()).isEqualTo(AiAnalysisStatus.PENDING);

        texts.remove(1L);
        texts.remove(4L);
        quota.clear();
        aiAnalysisService.retryPending();
        awaitIdle();

        assertThat(analysisRepository.findByTargetAndTargetId(AiAnalysis.MEMES, 4L)).isEmpty();
        assertThat(result(1L).getStatus()).isEqualTo(AiAnalysisStatus.DONE);
    }

    @Test
    @DisplayName("작성자가 문서를 지우면 그 문서의 검토 결과도 지워 'AI 확인 필요'에 남지 않는다")
    void 문서_삭제() {
        texts.put(1L, "표시");
        flag("표시", "ad", "광고");
        opinionsChanged(1L);
        assertThat(aiAnalysisService.getMemeIdsToCheck()).hasSize(1);

        transactionTemplate.executeWithoutResult(status -> eventPublisher.publishEvent(new MemeDeletedEvent(1L, null)));

        assertThat(analysisRepository.findByTargetAndTargetId(AiAnalysis.MEMES, 1L)).isEmpty();
        assertThat(aiAnalysisService.getMemeIdsToCheck()).isEmpty();
    }

    @Test
    @DisplayName("확인: 표시되지 않은 문서는 AI_ANALYSIS_NOT_FOUND, 숨김·경고로 확인하면 관리자 id 없이 확인한다(표시 없으면 아무것도 안 함)")
    void 확인() {
        texts.put(1L, "표시");
        texts.put(2L, "괜찮음");
        flag("표시", "sexual", "선정적");
        opinionsChanged(1L, 2L);

        assertThatThrownBy(() -> aiAnalysisService.checkMeme(2L, 7L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(AiAnalysisErrorCode.AI_ANALYSIS_NOT_FOUND);
        aiAnalysisService.checkMemeByModeration(2L);
        aiAnalysisService.checkMemeByModeration(99L);
        assertThat(result(2L).getCheckedAt()).isNull();

        aiAnalysisService.checkMemeByModeration(1L);
        assertThat(result(1L).getCheckedAt()).isNotNull();
        assertThat(result(1L).getCheckedBy()).isNull();
        assertThat(aiAnalysisService.getMemeIdsToCheck()).isEmpty();
    }

    @Test
    @DisplayName("채우기: 이미 검토한 문서는 빼고 대기열에 넣고, 다 채우지 못했으면 다음 시작점을 준다")
    void 채우기() {
        texts.put(1L, "글1");
        texts.put(2L, "글2");
        opinionsChanged(1L);
        when(memeTextService.getVisibleMemeIds(0L, 2)).thenReturn(List.of(1L, 2L));
        when(memeTextService.getVisibleMemeIds(2L, 2)).thenReturn(List.of());

        AdminMemesAiBackfillResponse first = aiAnalysisService.backfillMemes(0L, 2);
        awaitIdle();
        AdminMemesAiBackfillResponse last = aiAnalysisService.backfillMemes(2L, 2);

        assertThat(first.queued()).isEqualTo(1);
        assertThat(first.nextAfterId()).isEqualTo(2L);
        assertThat(result(2L).getStatus()).isEqualTo(AiAnalysisStatus.DONE);
        assertThat(last.queued()).isZero();
        assertThat(last.nextAfterId()).isNull();
    }
}
