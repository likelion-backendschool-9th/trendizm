package com.trendizm.backend.accuse.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.accuse.application.dto.AccuseDetailResponse;
import com.trendizm.backend.accuse.application.dto.AccuseTargetSummary;
import com.trendizm.backend.accuse.application.dto.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.response.PageResponse;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class AccuseAdminQueryTest {

    private static final String TARGET = "memes";

    @Autowired
    private AccuseService accuseService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long accuse(String target, Long targetId, Long userId, String reason, String description) {
        return accuseService.accuse(new CreateAccuseCommand(target, targetId, 99L, userId, reason, description)).id();
    }

    private void setCreatedAt(Long accuseId, LocalDateTime createdAt) {
        jdbcTemplate.update("UPDATE accuses SET created_at = ? WHERE id = ?", createdAt, accuseId);
    }

    @Test
    @DisplayName("대기 신고가 많은 순으로, 사유별 건수(사유 순서, 0건 제외)와 마지막 신고 시각을 준다. 처리된 신고와 다른 대상 종류는 세지 않는다")
    void 신고_목록() {
        accuse(TARGET, 1L, 1L, "etc", "이상해요");
        accuse(TARGET, 1L, 2L, "hate", null);
        accuse(TARGET, 1L, 3L, "hate", null);
        accuse(TARGET, 2L, 1L, "ad", null);
        accuse(TARGET, 3L, 1L, "hate", null);
        accuseService.closeOpenAccuses(TARGET, 3L);
        accuse("meme_comments", 1L, 1L, "hate", null);

        PageResponse<AccuseTargetSummary> page = accuseService.getOpenAccuseSummaries(TARGET, 0, 20);

        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(page.content()).extracting(AccuseTargetSummary::targetId).containsExactly(1L, 2L);
        AccuseTargetSummary first = page.content().get(0);
        assertThat(first.openCount()).isEqualTo(3);
        assertThat(first.reasonCounts()).containsExactly(Map.entry("hate", 2L), Map.entry("etc", 1L));
        assertThat(first.lastAccusedAt()).isNotNull();
        assertThat(page.content().get(1).reasonCounts()).containsExactly(Map.entry("ad", 1L));
    }

    @Test
    @DisplayName("신고 수가 같으면 마지막 신고가 최근인 대상이 먼저이고, 페이지로 나눠 준다")
    void 같은_수_정렬과_페이지() {
        Long old = accuse(TARGET, 1L, 1L, "hate", null);
        Long recent = accuse(TARGET, 2L, 1L, "hate", null);
        Long middle = accuse(TARGET, 3L, 1L, "hate", null);
        setCreatedAt(old, LocalDateTime.of(2026, 11, 1, 9, 0));
        setCreatedAt(recent, LocalDateTime.of(2026, 11, 3, 9, 0));
        setCreatedAt(middle, LocalDateTime.of(2026, 11, 2, 9, 0));

        PageResponse<AccuseTargetSummary> first = accuseService.getOpenAccuseSummaries(TARGET, 0, 2);
        PageResponse<AccuseTargetSummary> second = accuseService.getOpenAccuseSummaries(TARGET, 1, 2);

        assertThat(first.content()).extracting(AccuseTargetSummary::targetId).containsExactly(2L, 3L);
        assertThat(first.hasNext()).isTrue();
        assertThat(first.totalElements()).isEqualTo(3);
        assertThat(second.content()).extracting(AccuseTargetSummary::targetId).containsExactly(1L);
        assertThat(first.content().get(0).lastAccusedAt()).isEqualTo(LocalDateTime.of(2026, 11, 3, 9, 0));
    }

    @Test
    @DisplayName("대기 신고가 없으면 빈 목록")
    void 빈_목록() {
        accuse(TARGET, 1L, 1L, "hate", null);
        accuseService.closeOpenAccuses(TARGET, 1L);

        assertThat(accuseService.getOpenAccuseSummaries(TARGET, 0, 20).content()).isEmpty();
        assertThat(accuseService.getOpenAccuses(TARGET, 1L)).isEmpty();
    }

    @Test
    @DisplayName("대상 하나의 대기 신고를 오래된 순으로, 신고한 회원 id와 함께 준다")
    void 신고_상세() {
        accuse(TARGET, 1L, 7L, "etc", "  욕설이 섞여 있어요 ");
        accuse(TARGET, 1L, 8L, "hate", null);
        accuse(TARGET, 2L, 9L, "hate", null);

        List<AccuseDetailResponse> details = accuseService.getOpenAccuses(TARGET, 1L);

        assertThat(details).extracting(AccuseDetailResponse::userId).containsExactly(7L, 8L);
        assertThat(details.get(0).reason()).isEqualTo("etc");
        assertThat(details.get(0).description()).isEqualTo("욕설이 섞여 있어요");
        assertThat(details.get(0).createdAt()).isNotNull();
    }
}
