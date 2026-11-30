package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.trendizm.backend.embedding.application.dto.SaveEmbeddingCommand;
import com.trendizm.backend.embedding.application.port.EmbeddingService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.lookup.application.dto.MemeEmbeddingBackfillResult;
import com.trendizm.backend.lookup.application.dto.MemeVisibilityChangedEvent;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeEmbeddingService;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

/** embedding(다른 도메인)은 in 포트를 mock으로 바꿔 lookup이 무엇을 넘기는지만 본다 */
@SpringBootTest
@Transactional
@RecordApplicationEvents
class MemeEmbeddingServiceTest {

    @Autowired
    private MemeEmbeddingService memeEmbeddingService;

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
        interpretationRepository.addVoteCounts(saved.getId(), agree, 0);
        return saved;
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

        memeEmbeddingService.refresh(lucky.getId());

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
    @DisplayName("숨긴 문서와 없는 문서는 임베딩을 지운다")
    void 숨김_문서는_삭제() {
        lucky.hide();
        memeRepository.save(lucky);

        memeEmbeddingService.refresh(lucky.getId());
        memeEmbeddingService.refresh(-1L);

        verify(embeddingService).delete(Meme.TABLE_NAME, lucky.getId());
        verify(embeddingService).delete(Meme.TABLE_NAME, -1L);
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

        MemeEmbeddingBackfillResult first = memeEmbeddingService.backfill(start, 2);
        MemeEmbeddingBackfillResult second = memeEmbeddingService.backfill(first.nextAfterId(), 2);

        assertThat(first).isEqualTo(new MemeEmbeddingBackfillResult(2, warned.getId()));
        assertThat(second).isEqualTo(new MemeEmbeddingBackfillResult(1, null));
        ArgumentCaptor<SaveEmbeddingCommand> captor = ArgumentCaptor.forClass(SaveEmbeddingCommand.class);
        verify(embeddingService, org.mockito.Mockito.times(3)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(SaveEmbeddingCommand::targetId)
                .containsExactly(lucky.getId(), warned.getId(), last.getId());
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
