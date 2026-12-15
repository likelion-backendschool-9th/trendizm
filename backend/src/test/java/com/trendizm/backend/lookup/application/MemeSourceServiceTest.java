package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.trendizm.backend.lookup.application.dto.MemeSourceLinkResponse;
import com.trendizm.backend.lookup.application.dto.MemeSourceResponse;
import com.trendizm.backend.lookup.application.port.MemeEmbeddingService;
import com.trendizm.backend.lookup.application.port.MemeSourceService;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class MemeSourceServiceTest {

    @Autowired
    private MemeSourceService memeSourceService;

    @Autowired
    private MemeRepository memeRepository;

    @Autowired
    private MemeInterpretationRepository interpretationRepository;

    @MockitoBean
    private MemeEmbeddingService embeddingService;

    private void opinion(Meme meme, String meaning, int agree) {
        MemeInterpretation saved = interpretationRepository.save(
                MemeInterpretation.create(meme.getId(), 2L, meaning, meaning + " 설명"));
        interpretationRepository.addVoteCounts(saved.getId(), agree, 1);
    }

    @Test
    @DisplayName("공개·경고 문서를 넘긴 순서대로, 신뢰도 상위 의견 3개와 최신 동의 수를 붙여 준다")
    void 근거_조회() {
        Meme first = memeRepository.save(Meme.create("럭키비키", 1L, "https://youtu.be/lucky01", "원영적 사고"));
        Meme warned = Meme.create("경고단어", 1L, "https://youtu.be/warned1", null);
        warned.warn();
        warned = memeRepository.save(warned);
        opinion(first, "넷째", 1);
        opinion(first, "첫째", 9);
        opinion(first, "셋째", 3);
        opinion(first, "둘째", 5);

        List<MemeSourceResponse> sources = memeSourceService.getSources(List.of(warned.getId(), first.getId()));

        assertThat(sources).extracting(MemeSourceResponse::word).containsExactly("경고단어", "럭키비키");
        assertThat(sources).extracting(MemeSourceResponse::warned).containsExactly(true, false);
        assertThat(sources.get(1).opinions()).containsExactly(
                new MemeSourceResponse.Opinion("첫째", "첫째 설명", 9, 1),
                new MemeSourceResponse.Opinion("둘째", "둘째 설명", 5, 1),
                new MemeSourceResponse.Opinion("셋째", "셋째 설명", 3, 1));
        verify(embeddingService, never()).refreshLater(first.getId());
    }

    @Test
    @DisplayName("숨긴 문서와 없는 문서는 빼고, 남아 있던 임베딩을 지우도록 맡긴다")
    void 숨긴_문서_정리() {
        Meme hidden = Meme.create("숨김", 1L, "https://youtu.be/hidden1", null);
        hidden.hide();
        hidden = memeRepository.save(hidden);

        assertThat(memeSourceService.getSources(List.of(hidden.getId(), -1L))).isEmpty();

        verify(embeddingService).refreshLater(hidden.getId());
        verify(embeddingService).refreshLater(-1L);
        assertThat(memeSourceService.getSources(List.of())).isEmpty();
    }

    @Test
    @DisplayName("지난 근거의 단어와 출처는 공개·경고 문서만 주고, 임베딩은 건드리지 않는다")
    void 지난_근거() {
        Meme shown = memeRepository.save(Meme.create("럭키비키", 1L, "https://youtube.com/watch?v=lucky01", "원영적 사고"));
        Meme warned = Meme.create("경고단어", 1L, "https://youtube.com/watch?v=warned1", null);
        warned.warn();
        warned = memeRepository.save(warned);
        Meme hidden = Meme.create("숨김", 1L, "https://youtube.com/watch?v=hidden1", null);
        hidden.hide();
        hidden = memeRepository.save(hidden);

        assertThat(memeSourceService.getLinks(List.of(shown.getId(), warned.getId(), hidden.getId(), -1L)))
                .containsExactlyInAnyOrder(
                        new MemeSourceLinkResponse(shown.getId(), "럭키비키", "원영적 사고", "https://youtube.com/watch?v=lucky01", false),
                        new MemeSourceLinkResponse(warned.getId(), "경고단어", null, "https://youtube.com/watch?v=warned1", true));
        assertThat(memeSourceService.getLinks(List.of())).isEmpty();
        verify(embeddingService, never()).refreshLater(hidden.getId());
    }
}
