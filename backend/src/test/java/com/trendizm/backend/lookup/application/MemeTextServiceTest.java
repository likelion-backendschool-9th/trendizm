package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.lookup.application.port.MemeTextService;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** AI 판단 보조가 쓰는 문서 글(#60 4번). 임베딩과 같은 글을 준다 */
@SpringBootTest
@Transactional
class MemeTextServiceTest {

    @Autowired private MemeTextService memeTextService;
    @Autowired private MemeRepository memeRepository;
    @Autowired private MemeInterpretationRepository interpretationRepository;

    private Meme lucky;
    private Meme hidden;
    private Meme deleted;

    @BeforeEach
    void setUp() {
        lucky = memeRepository.save(Meme.create("럭키비키", 1L, "https://youtu.be/text01", " 원영적 사고 "));
        interpretationRepository.save(MemeInterpretation.create(lucky.getId(), 1L, "긍정적으로 생각하기", "안 좋은 일도 좋게 보는 말"));
        hidden = memeRepository.save(Meme.create("숨긴말", 1L, "https://youtu.be/text02", null));
        hidden.hide();
        deleted = memeRepository.save(Meme.create("지운말", 1L, "https://youtu.be/text03", null));
        deleted.markDeleted(LocalDateTime.now());
    }

    @Test
    @DisplayName("공개 문서는 단어·제목·의견 글을 주고, 숨기거나 지웠거나 없는 문서는 비어 있다")
    void 문서_글() {
        assertThat(memeTextService.getText(lucky.getId()))
                .hasValue("단어: 럭키비키\n제목: 원영적 사고\n의견:\n- 긍정적으로 생각하기: 안 좋은 일도 좋게 보는 말");
        assertThat(memeTextService.getText(hidden.getId())).isEmpty();
        assertThat(memeTextService.getText(deleted.getId())).isEmpty();
        assertThat(memeTextService.getText(9_999L)).isEmpty();
    }

    @Test
    @DisplayName("채우기용 id는 afterId보다 큰 공개·경고 문서만 id 순으로 limit개")
    void 공개_문서_id() {
        Long before = lucky.getId() - 1;
        assertThat(memeTextService.getVisibleMemeIds(before, 10)).containsExactly(lucky.getId());
        assertThat(memeTextService.getVisibleMemeIds(lucky.getId(), 10)).isEmpty();
    }
}
