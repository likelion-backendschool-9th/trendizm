package com.trendizm.backend.accuse.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.trendizm.backend.accuse.application.dto.AccuseDetailResponse;
import com.trendizm.backend.accuse.application.dto.AccuseTargetSummaryResponse;
import com.trendizm.backend.accuse.application.dto.ClosedAccuseSummaryResponse;
import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.response.PageResponse;
import jakarta.persistence.EntityManager;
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

    /** 처리됨 목록의 기간. 테스트에서 쓰는 처리 시각보다 앞이다 */
    private static final LocalDateTime SINCE = LocalDateTime.of(2026, 10, 1, 0, 0);

    @Autowired
    private AccuseService accuseService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    private Long accuse(String target, Long targetId, Long userId, String reason, String description) {
        return accuseService.accuseLookupMeme(
                new CreateAccuseCommand(target, targetId, 99L, userId, reason, description)).id();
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
        accuseService.closeOpenAccuses(TARGET, 3L, "hidden");
        accuse("meme_comments", 1L, 1L, "hate", null);

        PageResponse<AccuseTargetSummaryResponse> page = accuseService.getOpenAccuseSummaries(List.of(TARGET), 0, 20);

        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(page.content()).extracting(AccuseTargetSummaryResponse::targetId).containsExactly(1L, 2L);
        AccuseTargetSummaryResponse first = page.content().get(0);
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

        PageResponse<AccuseTargetSummaryResponse> first = accuseService.getOpenAccuseSummaries(List.of(TARGET), 0, 2);
        PageResponse<AccuseTargetSummaryResponse> second = accuseService.getOpenAccuseSummaries(List.of(TARGET), 1, 2);

        assertThat(first.content()).extracting(AccuseTargetSummaryResponse::targetId).containsExactly(2L, 3L);
        assertThat(first.hasNext()).isTrue();
        assertThat(first.totalElements()).isEqualTo(3);
        assertThat(second.content()).extracting(AccuseTargetSummaryResponse::targetId).containsExactly(1L);
        assertThat(first.content().get(0).lastAccusedAt()).isEqualTo(LocalDateTime.of(2026, 11, 3, 9, 0));

        setCreatedAt(accuse(TARGET, 2L, 2L, "hate", null), LocalDateTime.of(2026, 11, 5, 9, 0));
        AccuseTargetSummaryResponse twice = accuseService.getOpenAccuseSummaries(List.of(TARGET), 0, 1).content().get(0);
        assertThat(twice.targetId()).isEqualTo(2L);
        assertThat(twice.firstAccusedAt()).isEqualTo(LocalDateTime.of(2026, 11, 3, 9, 0));
        assertThat(twice.lastAccusedAt()).isEqualTo(LocalDateTime.of(2026, 11, 5, 9, 0));
    }

    @Test
    @DisplayName("대기 신고가 없거나 대상 테이블을 하나도 주지 않으면 빈 목록")
    void 빈_목록() {
        accuse(TARGET, 1L, 1L, "hate", null);
        accuseService.closeOpenAccuses(TARGET, 1L, "dismissed");

        assertThat(accuseService.getOpenAccuseSummaries(List.of(TARGET), 0, 20).content()).isEmpty();
        assertThat(accuseService.getOpenAccuses(TARGET, 1L)).isEmpty();
        assertThat(accuseService.getOpenAccuseSummaries(List.of(), 0, 20).totalElements()).isZero();
        assertThat(accuseService.getClosedAccuseSummaries(List.of(), SINCE, 0, 20).content()).isEmpty();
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

    @Test
    @DisplayName("여러 대상 테이블을 한 목록으로 준다. 같은 id라도 테이블이 다르면 다른 대상이고, 사유별 건수도 따로 센다")
    void 여러_종류_목록() {
        accuse(TARGET, 1L, 1L, "hate", null);
        accuse("meme_comments", 1L, 1L, "ad", null);
        accuse("meme_comments", 1L, 2L, "ad", null);
        accuse("ratings", 5L, 1L, "etc", "기타 사유");
        accuse("items", 9L, 1L, "hate", null);

        PageResponse<AccuseTargetSummaryResponse> page =
                accuseService.getOpenAccuseSummaries(List.of(TARGET, "meme_comments", "ratings"), 0, 20);

        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.content()).extracting(AccuseTargetSummaryResponse::target).first().isEqualTo("meme_comments");
        AccuseTargetSummaryResponse comment = page.content().get(0);
        assertThat(comment.targetId()).isEqualTo(1L);
        assertThat(comment.openCount()).isEqualTo(2);
        assertThat(comment.reasonCounts()).containsExactly(Map.entry("ad", 2L));
        AccuseTargetSummaryResponse meme = page.content().stream().filter(s -> s.target().equals(TARGET)).findFirst().orElseThrow();
        assertThat(meme.reasonCounts()).containsExactly(Map.entry("hate", 1L));
        assertThat(page.content()).extracting(AccuseTargetSummaryResponse::target).doesNotContain("items");
    }

    @Test
    @DisplayName("처리됨 목록: 처리된 신고가 있는 대상을 최근 처리 순으로, 처리된 신고 수·사유별 건수·마지막 처리를 준다")
    void 처리됨_목록() {
        Long a = accuse(TARGET, 1L, 1L, "hate", null);
        Long b = accuse(TARGET, 1L, 2L, "ad", null);
        accuse(TARGET, 2L, 1L, "hate", null);
        accuse("ratings", 3L, 1L, "hate", null);
        accuseService.closeOpenAccuses(TARGET, 1L, "dismissed");
        accuseService.closeOpenAccuses(TARGET, 2L, "hidden");
        accuseService.closeOpenAccuses("ratings", 3L, "dismissed");
        jdbcTemplate.update("UPDATE accuses SET closed_at = ? WHERE id IN (?, ?)",
                LocalDateTime.of(2026, 11, 1, 9, 0), a, b);
        accuse(TARGET, 1L, 3L, "etc", "다시 신고");
        accuseService.closeOpenAccuses(TARGET, 1L, "warned");
        accuse(TARGET, 1L, 4L, "hate", null);

        PageResponse<ClosedAccuseSummaryResponse> page = accuseService.getClosedAccuseSummaries(List.of(TARGET), SINCE, 0, 20);

        assertThat(page.totalElements()).isEqualTo(2);
        ClosedAccuseSummaryResponse warned = page.content().stream().filter(s -> s.targetId().equals(1L)).findFirst().orElseThrow();
        assertThat(warned.closedCount()).isEqualTo(3);
        assertThat(warned.closeAction()).isEqualTo("warned");
        assertThat(warned.reasonCounts())
                .containsExactly(Map.entry("hate", 1L), Map.entry("ad", 1L), Map.entry("etc", 1L));
        assertThat(page.content().stream().filter(s -> s.targetId().equals(2L)).findFirst().orElseThrow().closeAction())
                .isEqualTo("hidden");
        assertThat(accuseService.getClosedAccuses(TARGET, 1L))
                .extracting(AccuseDetailResponse::closeAction).containsExactly("dismissed", "dismissed", "warned");
        assertThat(accuseService.getOpenAccuses(TARGET, 1L)).hasSize(1);
    }

    @Test
    @DisplayName("처리됨 목록은 마지막 처리 시각이 최근인 대상이 먼저다. 처리 결과를 남기기 전 신고는 closeAction이 null")
    void 처리됨_정렬() {
        Long old = accuse(TARGET, 1L, 1L, "hate", null);
        Long recent = accuse(TARGET, 2L, 1L, "hate", null);
        jdbcTemplate.update("UPDATE accuses SET closed_at = ? WHERE id = ?", LocalDateTime.of(2026, 11, 1, 9, 0), old);
        jdbcTemplate.update("UPDATE accuses SET closed_at = ?, close_action = 'HIDDEN' WHERE id = ?",
                LocalDateTime.of(2026, 11, 2, 9, 0), recent);

        PageResponse<ClosedAccuseSummaryResponse> first = accuseService.getClosedAccuseSummaries(List.of(TARGET), SINCE, 0, 1);

        assertThat(first.content()).extracting(ClosedAccuseSummaryResponse::targetId).containsExactly(2L);
        assertThat(first.hasNext()).isTrue();
        assertThat(first.content().get(0).lastClosedAt()).isEqualTo(LocalDateTime.of(2026, 11, 2, 9, 0));
        ClosedAccuseSummaryResponse legacy = accuseService.getClosedAccuseSummaries(List.of(TARGET), SINCE, 1, 1).content().get(0);
        assertThat(legacy.targetId()).isEqualTo(1L);
        assertThat(legacy.closeAction()).isNull();
    }

    @Test
    @DisplayName("처리됨 목록은 since 이후에 처리된 대상만 주고(경계 포함), 신고 수는 그 대상의 처리된 신고를 기간과 상관없이 센다")
    void 처리됨_기간() {
        Long before = accuse(TARGET, 1L, 1L, "hate", null);
        Long boundary = accuse(TARGET, 2L, 1L, "hate", null);
        Long older = accuse(TARGET, 2L, 2L, "ad", null);
        accuseService.closeOpenAccuses(TARGET, 1L, "hidden");
        accuseService.closeOpenAccuses(TARGET, 2L, "dismissed");
        setClosed(before, SINCE.minusSeconds(1), "HIDDEN");
        setClosed(boundary, SINCE, "HIDDEN");
        setClosed(older, SINCE.minusDays(30), "DISMISSED");

        PageResponse<ClosedAccuseSummaryResponse> page = accuseService.getClosedAccuseSummaries(List.of(TARGET), SINCE, 0, 20);

        assertThat(page.totalElements()).isEqualTo(1);
        ClosedAccuseSummaryResponse summary = page.content().get(0);
        assertThat(summary.targetId()).isEqualTo(2L);
        assertThat(summary.closedCount()).isEqualTo(2);
        assertThat(summary.closeAction()).isEqualTo("hidden");
        assertThat(accuseService.getClosedAccuses(TARGET, 2L)).hasSize(2);
    }

    @Test
    @DisplayName("처리됨 목록: 테이블이 다르면 id가 같아도 신고 수와 마지막 처리를 따로 구한다")
    void 처리됨_여러_종류() {
        accuse(TARGET, 1L, 1L, "hate", null);
        accuse("ratings", 1L, 1L, "ad", null);
        accuse("ratings", 1L, 2L, "ad", null);
        accuseService.closeOpenAccuses(TARGET, 1L, "warned");
        accuseService.closeOpenAccuses("ratings", 1L, "dismissed");

        List<ClosedAccuseSummaryResponse> content = accuseService.getClosedAccuseSummaries(
                List.of(TARGET, "ratings"), SINCE, 0, 20).content();

        assertThat(content).extracting(ClosedAccuseSummaryResponse::target, ClosedAccuseSummaryResponse::closedCount,
                        ClosedAccuseSummaryResponse::closeAction)
                .containsExactlyInAnyOrder(tuple(TARGET, 1L, "warned"), tuple("ratings", 2L, "dismissed"));
    }

    private void setClosed(Long id, LocalDateTime closedAt, String action) {
        entityManager.flush();
        jdbcTemplate.update("UPDATE accuses SET closed_at = ?, close_action = ? WHERE id = ?", closedAt, action, id);
    }
}
