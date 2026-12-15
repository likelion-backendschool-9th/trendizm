package com.trendizm.backend.accuse.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.accuse.application.dto.ReceivedAccuseResponse;
import com.trendizm.backend.accuse.application.dto.ReceivedAccuseStatsResponse;
import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.response.PageResponse;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.Comparator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 한 회원이 받은 신고(그 회원의 글이 신고된 것) 조회 (#173). 신고는 대상이 실제로 있는지 보지 않아 id만 넘긴다 */
@SpringBootTest
@Transactional
class ReceivedAccuseQueryTest {

    private static final Long OWNER = 7001L;
    private static final Long OTHER_OWNER = 7002L;

    @Autowired
    private AccuseService accuseService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    private Long open;
    private Long hidden;
    private Long legacy;

    /**
     * OWNER가 받은 신고 6건: 의견(대기, 당시 글 있음), 댓글(숨김), 질문 글(기각), 처리 결과를 남기기 전에 닫힌 신고,
     * 추천 아이템(광고 표시), 밈 문서(단어 경고).
     * 다른 회원이 받은 신고 1건은 섞이지 않아야 한다
     */
    @BeforeEach
    void setUp() {
        open = accuse("meme_interpretations", 1L, OWNER, 1L, "hate", "신고 당시 글");
        hidden = accuse("meme_comments", 2L, OWNER, 1L, "ad", "댓글 글");
        accuseService.closeOpenAccuses("meme_comments", 2L, "hidden");
        accuse("item_questions", 3L, OWNER, 1L, "etc", null);
        accuseService.closeOpenAccuses("item_questions", 3L, "dismissed");
        legacy = accuse("ratings", 4L, OWNER, 1L, "false_info", null);
        // 엔티티를 거치지 않고 바꾸므로 먼저 반영하고(flush) 바꾼 뒤 비워(clear) 다음 조회가 DB를 읽게 한다
        entityManager.flush();
        jdbcTemplate.update("UPDATE accuses SET closed_at = ? WHERE id = ?", LocalDateTime.now(), legacy);
        entityManager.clear();
        accuse("items", 5L, OWNER, 2L, "ad", null);
        accuseService.closeOpenAccuses("items", 5L, "ad_marked");
        accuse("memes", 7L, OWNER, 1L, "hate", null);
        accuseService.closeOpenAccuses("memes", 7L, "warned");
        accuse("memes", 6L, OTHER_OWNER, 1L, "hate", null);
    }

    private Long accuse(String target, Long targetId, Long owner, Long reporter, String reason, String content) {
        String description = "etc".equals(reason) ? "기타 사유" : null;
        return accuseService.accuseLookupMeme(
                new CreateAccuseCommand(target, targetId, owner, reporter, reason, description, content)).id();
    }

    @Test
    @DisplayName("받은 신고를 최신순으로 주고, 다른 회원이 받은 신고는 섞이지 않는다. 처리 결과와 신고 당시 글을 함께 준다")
    void 목록() {
        PageResponse<ReceivedAccuseResponse> page = accuseService.getReceivedAccuses(OWNER, 0, 10);

        assertThat(page.totalElements()).isEqualTo(6);
        // 등록 시각이 같으면 id가 큰(나중에 넣은) 신고가 먼저다
        assertThat(page.content()).extracting(ReceivedAccuseResponse::id)
                .isSortedAccordingTo(Comparator.reverseOrder());
        assertThat(page.content().getLast().id()).isEqualTo(open);
        ReceivedAccuseResponse first = page.content().getLast();
        assertThat(first.target()).isEqualTo("meme_interpretations");
        assertThat(first.reason()).isEqualTo("hate");
        assertThat(first.targetContent()).isEqualTo("신고 당시 글");
        assertThat(first.closedAt()).isNull();
        assertThat(first.closeAction()).isNull();
        ReceivedAccuseResponse hiddenOne = page.content().stream().filter(a -> a.id().equals(hidden)).findFirst()
                .orElseThrow();
        assertThat(hiddenOne.closeAction()).isEqualTo("hidden");
        assertThat(hiddenOne.closedAt()).isNotNull();
        ReceivedAccuseResponse legacyOne = page.content().stream().filter(a -> a.id().equals(legacy)).findFirst()
                .orElseThrow();
        assertThat(legacyOne.closedAt()).isNotNull();
        assertThat(legacyOne.closeAction()).isNull();
    }

    @Test
    @DisplayName("요약: 처리 대기, 조치(숨김·삭제), 광고 표시를 따로 센다. 기각·단어 경고·처리 결과 없이 닫힌 신고는 조치에 넣지 않는다")
    void 요약() {
        assertThat(accuseService.getReceivedAccuseStats(OWNER)).isEqualTo(new ReceivedAccuseStatsResponse(1, 1, 1));
        assertThat(accuseService.getReceivedAccuseStats(OTHER_OWNER)).isEqualTo(new ReceivedAccuseStatsResponse(1, 0, 0));
        assertThat(accuseService.getReceivedAccuseStats(-1L)).isEqualTo(new ReceivedAccuseStatsResponse(0, 0, 0));
    }

    @Test
    @DisplayName("조치·광고 표시는 글 수로 센다: 신고 여러 건이 달린 글을 한 번 숨기면 1이고, 다른 테이블의 같은 id는 다른 글이다")
    void 조치는_글_수() {
        Long owner = 7003L;
        for (long reporter = 1; reporter <= 3; reporter++) {
            accuse("meme_comments", 9L, owner, reporter, "hate", null);
        }
        accuseService.closeOpenAccuses("meme_comments", 9L, "hidden");
        accuse("meme_interpretations", 9L, owner, 1L, "hate", null);
        accuseService.closeOpenAccuses("meme_interpretations", 9L, "deleted");
        accuse("items", 9L, owner, 1L, "ad", null);
        accuse("items", 9L, owner, 2L, "ad", null);
        accuseService.closeOpenAccuses("items", 9L, "ad_marked");

        assertThat(accuseService.getReceivedAccuseStats(owner)).isEqualTo(new ReceivedAccuseStatsResponse(0, 2, 1));
        assertThat(accuseService.getReceivedAccuses(owner, 0, 10).totalElements()).isEqualTo(6);
    }

    @Test
    @DisplayName("페이지로 나눠 준다")
    void 페이지() {
        PageResponse<ReceivedAccuseResponse> first = accuseService.getReceivedAccuses(OWNER, 0, 2);
        PageResponse<ReceivedAccuseResponse> last = accuseService.getReceivedAccuses(OWNER, 2, 2);

        assertThat(first.content()).hasSize(2);
        assertThat(first.hasNext()).isTrue();
        assertThat(last.content()).hasSize(2);
        assertThat(last.hasNext()).isFalse();
    }
}
