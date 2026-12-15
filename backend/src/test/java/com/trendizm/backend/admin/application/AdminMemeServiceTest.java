package com.trendizm.backend.admin.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.admin.application.dto.AdminMemesResponse;
import com.trendizm.backend.admin.application.port.AdminMemeService;
import com.trendizm.backend.admin.application.port.AdminModerationService;
import com.trendizm.backend.aianalysis.application.port.out.AiAnalysisRepository;
import com.trendizm.backend.aianalysis.domain.entity.AiAnalysis;
import com.trendizm.backend.aianalysis.domain.enums.AiAnalysisReason;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 밈 등록 관리의 AI 판단 보조(#60 4번): AI 확인 필요 탭, 행의 AI 표시, 문서 수, 확인 처리 */
@SpringBootTest
@Transactional
class AdminMemeServiceTest {

    @Autowired private AdminMemeService adminMemeService;
    @Autowired private AdminModerationService moderationService;
    @Autowired private MemeRepository memeRepository;
    @Autowired private AiAnalysisRepository analysisRepository;

    private Meme hate;
    private Meme ad;
    private Meme fine;
    private Meme checked;

    /** AI가 표시한 문서 둘(혐오, 광고), 문제없다고 본 문서, 표시됐지만 이미 확인한 문서 */
    @BeforeEach
    void setUp() {
        hate = memeRepository.save(Meme.create("억까말", 1L, "https://example.com/ai/1", null));
        ad = memeRepository.save(Meme.create("광고말", 1L, "https://example.com/ai/2", null));
        fine = memeRepository.save(Meme.create("럭키비키", 1L, "https://example.com/ai/3", null));
        checked = memeRepository.save(Meme.create("확인말", 1L, "https://example.com/ai/4", null));
        analyzed(hate, true, AiAnalysisReason.HATE, "특정 집단 비하");
        analyzed(ad, true, AiAnalysisReason.AD, "채널 홍보");
        analyzed(fine, false, null, null);
        analyzed(checked, true, AiAnalysisReason.ETC, "개인정보").check(7L, LocalDateTime.now());
    }

    private AiAnalysis analyzed(Meme meme, boolean flagged, AiAnalysisReason reason, String explanation) {
        AiAnalysis analysis = AiAnalysis.create(AiAnalysis.MEMES, meme.getId(), "hash");
        analysis.complete(flagged, reason, explanation, null, "flash-lite", LocalDateTime.now());
        return analysisRepository.save(analysis);
    }

    private List<Long> aiTab() {
        return adminMemeService.getMemes("ai", null, 0, 20).content().stream().map(AdminMemesResponse::id).toList();
    }

    @Test
    @DisplayName("AI 확인 필요(status=ai)는 표시됐고 아직 확인하지 않은 문서만 최신순. 행에는 그때만 AI 표시가 붙고, 문서 수에도 센다")
    void AI_확인_필요() {
        assertThat(aiTab()).containsExactly(ad.getId(), hate.getId());
        assertThat(adminMemeService.getMemes(" AI ", "광고", 0, 20).content()).extracting(AdminMemesResponse::id)
                .containsExactly(ad.getId());

        List<AdminMemesResponse> all = adminMemeService.getMemes("all", null, 0, 20).content();
        AdminMemesResponse hateRow = all.stream().filter(row -> row.id().equals(hate.getId())).findFirst().orElseThrow();
        assertThat(hateRow.ai()).isEqualTo(new AdminMemesResponse.AiFlag("hate", "혐오·비하", "특정 집단 비하"));
        assertThat(all).filteredOn(row -> row.id().equals(fine.getId()) || row.id().equals(checked.getId()))
                .allSatisfy(row -> assertThat(row.ai()).isNull());
        assertThat(adminMemeService.getStats().aiToCheck()).isEqualTo(2);
    }

    @Test
    @DisplayName("AI 확인 필요 수는 목록과 같은 기준으로 센다: 지운 문서는 결과가 남아 있어도 세지 않는다")
    void 수와_목록_같은_기준() {
        hate.markDeleted(LocalDateTime.now());

        assertThat(aiTab()).containsExactly(ad.getId());
        assertThat(adminMemeService.getStats().aiToCheck()).isEqualTo(1);
    }

    @Test
    @DisplayName("AI 표시 지우기·숨김·경고를 하면 AI 확인 필요에서 빠진다")
    void 확인_처리() {
        adminMemeService.checkAi(ad.getId(), 7L);
        assertThat(aiTab()).containsExactly(hate.getId());

        moderationService.changeVisibility("memes", hate.getId(), true, "hate");
        assertThat(aiTab()).isEmpty();

        Meme warnLater = memeRepository.save(Meme.create("경고말", 1L, "https://example.com/ai/5", null));
        analyzed(warnLater, true, AiAnalysisReason.HATE, "욕설");
        moderationService.changeWarning(warnLater.getId(), true);
        assertThat(aiTab()).isEmpty();
        assertThat(adminMemeService.getStats().aiToCheck()).isZero();
    }
}
