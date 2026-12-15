package com.trendizm.backend.ranking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.ranking.application.dto.AdminRankingsLinkResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsNewResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsResponse;
import com.trendizm.backend.ranking.application.dto.RankingLinkResponse;
import com.trendizm.backend.ranking.application.dto.RankingResponse;
import com.trendizm.backend.ranking.application.dto.command.RankingDraft;
import com.trendizm.backend.ranking.application.dto.command.RankingLinkDraft;
import com.trendizm.backend.ranking.application.exception.RankingErrorCode;
import com.trendizm.backend.ranking.application.port.RankingEditService;
import com.trendizm.backend.ranking.application.port.RankingService;
import com.trendizm.backend.ranking.application.port.out.RankingLinkRepository;
import com.trendizm.backend.ranking.application.port.out.RankingRepository;
import com.trendizm.backend.ranking.application.port.out.RankingTabRepository;
import com.trendizm.backend.ranking.domain.entity.TrendRanking;
import com.trendizm.backend.ranking.domain.entity.TrendRankingCategory;
import com.trendizm.backend.ranking.domain.entity.TrendRankingLink;
import com.trendizm.backend.ranking.domain.enums.Platform;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class RankingEditServiceTest {

    private static final LocalDateTime STARTED_AT = LocalDateTime.of(2025, 11, 24, 0, 0);
    private static final LocalDateTime COLLECTED_AT = LocalDateTime.of(2025, 12, 1, 11, 43);
    private static final LocalDateTime OLD_COLLECTED_AT = LocalDateTime.of(2025, 11, 23, 12, 4);

    private static final String URL_A = "https://www.youtube.com/watch?v=a";
    private static final String URL_B = "https://www.youtube.com/watch?v=b";
    private static final String URL_C = "https://www.youtube.com/watch?v=c";
    private static final String URL_D = "https://www.youtube.com/watch?v=d";
    private static final String URL_NEW = "https://www.youtube.com/watch?v=new";

    @Autowired
    private RankingEditService editService;

    @Autowired
    private RankingService rankingService;

    @Autowired
    private RankingRepository rankingRepository;

    @Autowired
    private RankingTabRepository tabRepository;

    @Autowired
    private RankingLinkRepository linkRepository;

    private Long categoryId;
    /** 최신 스냅샷의 순위. 번호가 곧 처음 순위다(ranks[1]이 1위). 0은 비워 둔다 */
    private final TrendRanking[] ranks = new TrendRanking[13];
    private TrendRanking old;
    private TrendRankingLink linkA;
    private TrendRankingLink linkB;
    private TrendRankingLink linkC;
    private TrendRankingLink linkD;
    private TrendRankingLink rank3Link;

    /**
     * youtube·food 최신 스냅샷은 1~12위(11위만 영문 키워드 Tmi). 1위에 링크 A(제목에 줄바꿈)·B, 2위에 C, 3위에 하나, 11위에 D.
     * 같은 카테고리의 예전 스냅샷 1위와, 순위가 없는 youtube·travel이 있다. 테스트가 끝나면 롤백된다
     */
    @BeforeEach
    void setUp() {
        categoryId = tabRepository.save(TrendRankingCategory.create(Platform.youtube, "food", "맛집/음식")).getId();
        tabRepository.save(TrendRankingCategory.create(Platform.youtube, "travel", "여행"));
        old = rankingRepository.save(TrendRanking.create(categoryId, Platform.youtube, 1, "예전 키워드", null, OLD_COLLECTED_AT));
        for (int rank = 1; rank <= 12; rank++) {
            ranks[rank] = rankingRepository.save(TrendRanking.create(categoryId, Platform.youtube, rank,
                    rank == 11 ? "Tmi" : "키워드 " + rank, STARTED_AT, COLLECTED_AT));
        }
        linkA = link(ranks[1], "제목\n둘째 줄", URL_A, 0);
        linkB = link(ranks[1], "B", URL_B, 1);
        linkC = link(ranks[2], "C", URL_C, 0);
        rank3Link = link(ranks[3], "3위", URL_A, 0);
        linkD = link(ranks[11], "D", URL_D, 0);
    }

    @Test
    @DisplayName("편집판 저장: 순위를 바꾸고(1·2위 맞바꿈) 키워드·링크를 고친다. 뺀 링크는 지우고, 10위 밖은 그대로다")
    void 저장() {
        List<RankingDraft> drafts = new ArrayList<>();
        drafts.add(new RankingDraft(ranks[2].getId(), "  키워드 2 고침 ",
                List.of(new RankingLinkDraft(linkC.getId(), "C 고침", " https://www.youtube.com/watch?v=c2 "))));
        drafts.add(new RankingDraft(ranks[1].getId(), "키워드 1", List.of(
                new RankingLinkDraft(linkB.getId(), "B", URL_B), new RankingLinkDraft(null, null, URL_NEW))));
        drafts.addAll(keep(3, 10));

        AdminRankingsResponse result = editService.saveBoard("youtube", "food", COLLECTED_AT, drafts);

        assertThat(snapshot()).extracting(TrendRanking::getId).containsExactly(ids(2, 1, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12));
        assertThat(snapshot()).extracting(TrendRanking::getRank).containsExactlyElementsOf(range(1, 12));
        assertThat(ranks[2].getKeyword()).isEqualTo("키워드 2 고침");
        assertThat(linkRepository.findById(linkA.getId())).isEmpty();
        assertThat(linksOf(ranks[1])).extracting(TrendRankingLink::getUrl, TrendRankingLink::getSortOrder, TrendRankingLink::getTitle)
                .containsExactly(tuple(URL_B, 0, "B"), tuple(URL_NEW, 1, null));
        assertThat(linkC.getTitle()).isEqualTo("C 고침");
        assertThat(linkC.getUrl()).isEqualTo("https://www.youtube.com/watch?v=c2");

        // 응답은 관리자 조회와 같다(10위 밖까지 전부)
        assertThat(result.collectedAt()).isEqualTo(COLLECTED_AT);
        assertThat(result.rankings()).extracting(RankingResponse::rank).containsExactlyElementsOf(range(1, 12));
        assertThat(result.rankings()).extracting(RankingResponse::keyword).startsWith("키워드 2 고침", "키워드 1");
        assertThat(result.rankings().get(1).links()).extracting(RankingLinkResponse::url).containsExactly(URL_B, URL_NEW);
        // 예전 스냅샷은 그대로다
        assertThat(rankingRepository.findById(old.getId())).isPresent();
    }

    @Test
    @DisplayName("편집판 저장: 링크 제목을 그대로 보내면 줄바꿈도 그대로 남는다")
    void 제목_줄바꿈_유지() {
        editService.saveBoard("youtube", "food", COLLECTED_AT, keep(1, 10));

        assertThat(linkA.getTitle()).isEqualTo("제목\n둘째 줄");
    }

    @Test
    @DisplayName("편집판 저장: 1~10위에서 뺀 순위는 링크와 함께 지운다. 맨 아래쪽 빈 순위(10위)는 빈 채로 남고, 10위 밖은 11위부터 그대로다")
    void 빼면_빈_순위로_남는다() {
        List<RankingDraft> drafts = new ArrayList<>(keep(1, 2));
        drafts.addAll(keep(4, 10));

        AdminRankingsResponse result = editService.saveBoard("youtube", "food", COLLECTED_AT, drafts);

        assertThat(rankingRepository.findById(ranks[3].getId())).isEmpty();
        assertThat(linkRepository.findById(rank3Link.getId())).isEmpty();
        assertThat(snapshot()).extracting(TrendRanking::getId).containsExactly(ids(1, 2, 4, 5, 6, 7, 8, 9, 10, 11, 12));
        assertThat(snapshot()).extracting(TrendRanking::getRank).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 11, 12);
        assertThat(result.rankings()).extracting(RankingResponse::rank, RankingResponse::keyword)
                .endsWith(tuple(9, "키워드 10"), tuple(11, "Tmi"), tuple(12, "키워드 12"));
        // 공개 조회에는 1~9위만 나온다
        assertThat(rankingService.getLatestSnapshot("youtube", "food").rankings()).extracting(RankingResponse::rank)
                .containsExactlyElementsOf(range(1, 9));
    }

    @Test
    @DisplayName("편집판 저장: 10위를 비워 둔 스냅샷을 다시 저장해도 11위는 10위 밖으로 남고 지워지지 않는다. 끌어다 넣으면 그 자리로 올라온다")
    void 비운_순위는_다음_저장에도_빈_채로() {
        // 9위·10위를 빼고, 9위 자리에 10위 밖의 12위를 끌어다 넣고, 10위는 비워 둔다
        List<RankingDraft> drafts = new ArrayList<>(keep(1, 8));
        drafts.addAll(keep(12, 12));
        editService.saveBoard("youtube", "food", COLLECTED_AT, drafts);

        assertThat(snapshot()).extracting(TrendRanking::getId).containsExactly(ids(1, 2, 3, 4, 5, 6, 7, 8, 12, 11));
        assertThat(snapshot()).extracting(TrendRanking::getRank).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 11);

        // 화면은 1~9위만 보내 다시 적용한다. 11위(Tmi)는 1~10위가 아니라서 목록에 없어도 지우지 않는다
        List<RankingDraft> again = new ArrayList<>(keep(1, 8));
        again.addAll(keep(12, 12));
        editService.saveBoard("youtube", "food", COLLECTED_AT, again);

        assertThat(snapshot()).extracting(TrendRanking::getRank).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 11);
        assertThat(linksOf(ranks[11])).extracting(TrendRankingLink::getId).containsExactly(linkD.getId());

        // 빈 10위에 11위를 끌어다 넣으면 10위가 된다
        List<RankingDraft> filled = new ArrayList<>(keep(1, 8));
        filled.addAll(keep(12, 12));
        filled.addAll(keep(11, 11));
        editService.saveBoard("youtube", "food", COLLECTED_AT, filled);

        assertThat(snapshot()).extracting(TrendRanking::getRank).containsExactlyElementsOf(range(1, 10));
        assertThat(ranks[11].getRank()).isEqualTo(10);
    }

    @Test
    @DisplayName("편집판 저장: 뺀 자리를 채우려고 10위 밖 순위를 id로 보내면 그 자리로 끌어 올리고, 링크도 1~10위처럼 고친다")
    void 십위_밖_순위를_id로_끌어_올린다() {
        // 1위를 빼고 2~10위가 한 칸씩 올라온 뒤, 11위(Tmi)가 10위로 들어온 모습. 11위의 링크 D는 제목을 고치고 새 링크를 붙인다
        List<RankingDraft> drafts = new ArrayList<>(keep(2, 10));
        drafts.add(new RankingDraft(ranks[11].getId(), "Tmi", List.of(
                new RankingLinkDraft(linkD.getId(), "D 고침", URL_D), new RankingLinkDraft(null, "새 링크", URL_NEW))));

        AdminRankingsResponse result = editService.saveBoard("youtube", "food", COLLECTED_AT, drafts);

        assertThat(rankingRepository.findById(ranks[1].getId())).isEmpty();
        assertThat(linkRepository.findById(linkA.getId())).isEmpty();
        assertThat(snapshot()).extracting(TrendRanking::getId).containsExactly(ids(2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12));
        assertThat(snapshot()).extracting(TrendRanking::getRank).containsExactlyElementsOf(range(1, 11));
        assertThat(linksOf(ranks[11])).extracting(TrendRankingLink::getUrl, TrendRankingLink::getSortOrder, TrendRankingLink::getTitle)
                .containsExactly(tuple(URL_D, 0, "D 고침"), tuple(URL_NEW, 1, "새 링크"));
        assertThat(result.rankings()).extracting(RankingResponse::rank, RankingResponse::keyword)
                .containsSubsequence(tuple(10, "Tmi"), tuple(11, "키워드 12"));
    }

    @Test
    @DisplayName("편집판 저장: id 없이 넣은 키워드가 10위 밖에 있으면(대소문자 무시) 그 순위를 링크와 함께 끌어 올리고, 넣은 링크 중 없는 주소만 붙인다")
    void 같은_키워드는_10위_밖에서_끌어_올린다() {
        List<RankingDraft> drafts = new ArrayList<>(keep(1, 9));
        drafts.add(new RankingDraft(null, "TMI", List.of(
                new RankingLinkDraft(null, "새 링크", URL_NEW), new RankingLinkDraft(null, "D와 같은 주소", URL_D))));

        editService.saveBoard("youtube", "food", COLLECTED_AT, drafts);

        // 10위(키워드 10)는 목록에 없어 지워졌고, 11위였던 순위가 10위가 된다
        assertThat(rankingRepository.findById(ranks[10].getId())).isEmpty();
        assertThat(snapshot()).extracting(TrendRanking::getId).containsExactly(ids(1, 2, 3, 4, 5, 6, 7, 8, 9, 11, 12));
        assertThat(ranks[11].getRank()).isEqualTo(10);
        assertThat(ranks[11].getKeyword()).isEqualTo("TMI");
        assertThat(linksOf(ranks[11])).extracting(TrendRankingLink::getUrl, TrendRankingLink::getSortOrder)
                .containsExactly(tuple(URL_D, 0), tuple(URL_NEW, 1));
    }

    @Test
    @DisplayName("편집판 저장: id 없는 새 키워드는 그 스냅샷의 수집 시각·집계 시작으로 만든다")
    void 새_순위() {
        List<RankingDraft> drafts = new ArrayList<>(keep(1, 9));
        drafts.add(new RankingDraft(null, "새 키워드", List.of(new RankingLinkDraft(null, "새 링크", URL_NEW))));

        editService.saveBoard("youtube", "food", COLLECTED_AT, drafts);

        TrendRanking created = snapshot().get(9);
        assertThat(Arrays.asList(ids(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12))).doesNotContain(created.getId());
        assertThat(created.getKeyword()).isEqualTo("새 키워드");
        assertThat(created.getRank()).isEqualTo(10);
        assertThat(created.getStartedAt()).isEqualTo(STARTED_AT);
        assertThat(linksOf(created)).extracting(TrendRankingLink::getUrl).containsExactly(URL_NEW);
        assertThat(snapshot()).extracting(TrendRanking::getId).endsWith(ranks[11].getId(), ranks[12].getId());
    }

    @Test
    @DisplayName("편집판 저장: 그사이 새 수집분이 올라왔거나, id가 그 스냅샷의 순위·그 순위의 링크가 아니면 RANKING_SNAPSHOT_CHANGED. 수집 전이면 RANKING_SNAPSHOT_NOT_FOUND")
    void 스냅샷이_바뀜() {
        assertErrorCode(() -> editService.saveBoard("youtube", "food", OLD_COLLECTED_AT, keep(1, 10)),
                RankingErrorCode.RANKING_SNAPSHOT_CHANGED);
        // 예전 스냅샷의 순위
        assertErrorCode(() -> editService.saveBoard("youtube", "food", COLLECTED_AT,
                        List.of(new RankingDraft(old.getId(), "예전 키워드", List.of()))),
                RankingErrorCode.RANKING_SNAPSHOT_CHANGED);
        // 끌어 올린 10위 밖 순위에 다른 순위의 링크
        assertErrorCode(() -> editService.saveBoard("youtube", "food", COLLECTED_AT, List.of(new RankingDraft(
                        ranks[11].getId(), "Tmi", List.of(new RankingLinkDraft(linkA.getId(), "A", URL_A))))),
                RankingErrorCode.RANKING_SNAPSHOT_CHANGED);
        assertErrorCode(() -> editService.saveBoard("youtube", "food", COLLECTED_AT, List.of(new RankingDraft(
                        ranks[2].getId(), "키워드 2", List.of(new RankingLinkDraft(linkA.getId(), "A", URL_A))))),
                RankingErrorCode.RANKING_SNAPSHOT_CHANGED);
        assertErrorCode(() -> editService.saveBoard("youtube", "food", COLLECTED_AT, List.of(new RankingDraft(
                        null, "새 키워드", List.of(new RankingLinkDraft(linkA.getId(), "A", URL_A))))),
                RankingErrorCode.RANKING_SNAPSHOT_CHANGED);
        assertErrorCode(() -> editService.saveBoard("youtube", "travel", COLLECTED_AT, List.of()),
                RankingErrorCode.RANKING_SNAPSHOT_NOT_FOUND);
        assertErrorCode(() -> editService.saveBoard("youtube", "nope", COLLECTED_AT, List.of()),
                RankingErrorCode.RANKING_CATEGORY_NOT_FOUND);

        assertThat(snapshot()).extracting(TrendRanking::getId).containsExactly(ids(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12));
    }

    @Test
    @DisplayName("편집판 저장: 같은 키워드(대소문자 무시, 10위 밖 포함)·한 순위의 같은 주소·같은 id가 있으면 아무것도 바꾸지 않는다")
    void 겹치면_저장하지_않음() {
        assertErrorCode(() -> editService.saveBoard("youtube", "food", COLLECTED_AT, List.of(
                        new RankingDraft(ranks[1].getId(), "Abc", List.of()), new RankingDraft(ranks[2].getId(), "ABC", List.of()))),
                RankingErrorCode.RANKING_KEYWORD_DUPLICATE);
        assertErrorCode(() -> editService.saveBoard("youtube", "food", COLLECTED_AT, List.of(
                        new RankingDraft(ranks[1].getId(), "tmi", List.of()))),
                RankingErrorCode.RANKING_KEYWORD_DUPLICATE);
        assertErrorCode(() -> editService.saveBoard("youtube", "food", COLLECTED_AT, List.of(new RankingDraft(
                        ranks[1].getId(), "키워드 1", List.of(new RankingLinkDraft(linkA.getId(), "A", URL_A),
                        new RankingLinkDraft(null, "A 다시", URL_A))))),
                RankingErrorCode.RANKING_LINK_DUPLICATE);
        assertErrorCode(() -> editService.saveBoard("youtube", "food", COLLECTED_AT, List.of(
                        keep(1, 1).getFirst(), new RankingDraft(ranks[1].getId(), "다른 키워드", List.of()))),
                RankingErrorCode.RANKING_LIST_INVALID);

        assertThat(snapshot()).extracting(TrendRanking::getId).containsExactly(ids(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12));
        assertThat(ranks[1].getKeyword()).isEqualTo("키워드 1");
        assertThat(linkRepository.findById(linkB.getId())).isPresent();
    }

    @Test
    @DisplayName("편집판 저장: 1~10위를 모두 비우면 RANKING_LIST_INVALID. 10위 밖이 없으면 스냅샷이 없어지고, 있어도 빈 순위는 채우지 않아 화면에 하나도 나오지 않는다")
    void 모두_빼기() {
        Long sportsId = tabRepository.save(TrendRankingCategory.create(Platform.youtube, "sports", "운동")).getId();
        rankingRepository.save(TrendRanking.create(sportsId, Platform.youtube, 1, "러닝", null, COLLECTED_AT));

        assertErrorCode(() -> editService.saveBoard("youtube", "sports", COLLECTED_AT, List.of()),
                RankingErrorCode.RANKING_LIST_INVALID);
        assertErrorCode(() -> editService.saveBoard("youtube", "food", COLLECTED_AT, List.of()),
                RankingErrorCode.RANKING_LIST_INVALID);
        assertThat(snapshot()).extracting(TrendRanking::getId).containsExactly(ids(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12));
    }

    @Test
    @DisplayName("새 수집분: 지금 시각(한국 시각, 초까지)으로 1위부터 만들고 가장 최근 순위가 된다. 예전 수집분은 그대로다")
    void 새_수집분() {
        LocalDateTime before = LocalDateTime.now(TrendRanking.COLLECTED_AT_ZONE).truncatedTo(ChronoUnit.SECONDS);

        AdminRankingsNewResponse created = editService.createSnapshot("youtube", "food", List.of(
                new RankingDraft(null, " 새 키워드 ", List.of(new RankingLinkDraft(null, "제목", URL_NEW))),
                new RankingDraft(null, "둘째", List.of())));

        LocalDateTime after = LocalDateTime.now(TrendRanking.COLLECTED_AT_ZONE);
        assertThat(created.collectedAt()).isBetween(before, after);
        assertThat(created.collectedAt().getNano()).isZero();
        assertThat(created.startedAt()).isNull();
        assertThat(created.rankings()).extracting(RankingResponse::rank, RankingResponse::keyword)
                .containsExactly(tuple(1, "새 키워드"), tuple(2, "둘째"));
        assertThat(created.rankings().getFirst().links()).extracting(RankingLinkResponse::title, RankingLinkResponse::url)
                .containsExactly(tuple("제목", URL_NEW));
        assertThat(rankingService.getAdminSnapshot("youtube", "food").collectedAt()).isEqualTo(created.collectedAt());
        assertThat(snapshot()).hasSize(12);
    }

    @Test
    @DisplayName("새 수집분: 순위가 없거나 id를 넣으면 RANKING_LIST_INVALID, 같은 키워드면 RANKING_KEYWORD_DUPLICATE")
    void 새_수집분_검사() {
        assertErrorCode(() -> editService.createSnapshot("youtube", "food", List.of()), RankingErrorCode.RANKING_LIST_INVALID);
        assertErrorCode(() -> editService.createSnapshot("youtube", "food", keep(1, 1)), RankingErrorCode.RANKING_LIST_INVALID);
        assertErrorCode(() -> editService.createSnapshot("youtube", "food", List.of(
                        new RankingDraft(null, "새", List.of(new RankingLinkDraft(linkA.getId(), "A", URL_A))))),
                RankingErrorCode.RANKING_LIST_INVALID);
        assertErrorCode(() -> editService.createSnapshot("youtube", "food", List.of(
                        new RankingDraft(null, "Abc", List.of()), new RankingDraft(null, "abc", List.of()))),
                RankingErrorCode.RANKING_KEYWORD_DUPLICATE);

        assertThat(rankingService.getAdminSnapshot("youtube", "food").collectedAt()).isEqualTo(COLLECTED_AT);
    }

    @Test
    @DisplayName("링크 고치기: 제목·주소를 바꾸고 빈 제목은 없앤다. 같은 순위에 같은 주소가 있으면 409, 다른 순위와는 겹쳐도 된다")
    void 링크_고치기() {
        AdminRankingsLinkResponse updated = editService.updateLink(linkA.getId(), "  새 제목 ", " https://www.youtube.com/watch?v=a2 ");

        assertThat(updated.title()).isEqualTo("새 제목");
        assertThat(updated.url()).isEqualTo("https://www.youtube.com/watch?v=a2");
        assertThat(editService.updateLink(linkA.getId(), "  ", URL_C).title()).isNull();
        assertErrorCode(() -> editService.updateLink(linkA.getId(), null, URL_B), RankingErrorCode.RANKING_LINK_DUPLICATE);
        assertErrorCode(() -> editService.updateLink(-1L, null, URL_A), RankingErrorCode.RANKING_LINK_NOT_FOUND);
        assertThat(linkA.getUrl()).isEqualTo(URL_C);
    }

    @Test
    @DisplayName("미분류는 편집판 저장·새 수집분 모두 RANKING_UNCATEGORIZED_LOCKED. 링크 하나씩 고치기는 된다")
    void 미분류는_링크만_고친다() {
        Long uncategorizedId = tabRepository.save(TrendRankingCategory.createUncategorized(Platform.youtube)).getId();
        TrendRanking ranking = rankingRepository.save(TrendRanking.create(uncategorizedId, Platform.youtube, 1,
                "미분류 키워드", STARTED_AT, COLLECTED_AT));
        TrendRankingLink link = link(ranking, "미분류", URL_A, 0);
        List<RankingDraft> same = List.of(new RankingDraft(ranking.getId(), "미분류 키워드",
                List.of(new RankingLinkDraft(link.getId(), "미분류", URL_A))));

        assertErrorCode(() -> editService.saveBoard("youtube", "uncategorized", COLLECTED_AT, same),
                RankingErrorCode.RANKING_UNCATEGORIZED_LOCKED);
        assertErrorCode(() -> editService.saveBoard("youtube", "uncategorized", COLLECTED_AT, List.of()),
                RankingErrorCode.RANKING_UNCATEGORIZED_LOCKED);
        assertErrorCode(() -> editService.createSnapshot("youtube", "uncategorized",
                        List.of(new RankingDraft(null, "새", List.of()))),
                RankingErrorCode.RANKING_UNCATEGORIZED_LOCKED);

        assertThat(editService.updateLink(link.getId(), "고친 제목", URL_B).title()).isEqualTo("고친 제목");
        assertThat(rankingService.getAdminSnapshot("youtube", "uncategorized").rankings())
                .extracting(RankingResponse::keyword).containsExactly("미분류 키워드");
    }

    /** 처음 순위 from~to를 그대로(id, 키워드, 링크) 보내는 줄 */
    private List<RankingDraft> keep(int from, int to) {
        return IntStream.rangeClosed(from, to)
                .mapToObj(rank -> new RankingDraft(ranks[rank].getId(), ranks[rank].getKeyword(), linksOf(ranks[rank]).stream()
                        .map(link -> new RankingLinkDraft(link.getId(), link.getTitle(), link.getUrl()))
                        .toList()))
                .toList();
    }

    /** 처음 순위 번호들의 id */
    private Long[] ids(int... originalRanks) {
        return Arrays.stream(originalRanks).mapToObj(rank -> ranks[rank].getId()).toArray(Long[]::new);
    }

    private static List<Integer> range(int from, int to) {
        return IntStream.rangeClosed(from, to).boxed().toList();
    }

    /** 최신 스냅샷의 순위 전부(순위 순) */
    private List<TrendRanking> snapshot() {
        return rankingRepository.findByPlatformAndCategoryIdAndCollectedAtOrderByRankAsc(Platform.youtube, categoryId, COLLECTED_AT);
    }

    private List<TrendRankingLink> linksOf(TrendRanking ranking) {
        return linkRepository.findByRankingIdInOrderBySortOrderAscIdAsc(List.of(ranking.getId()));
    }

    private TrendRankingLink link(TrendRanking ranking, String title, String url, int sortOrder) {
        return linkRepository.save(TrendRankingLink.create(ranking.getId(), title, url, null, null, null, sortOrder));
    }

    private static void assertErrorCode(ThrowingCallable call, ErrorCode errorCode) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class, e ->
                assertThat(e.getErrorCode()).isEqualTo(errorCode));
    }
}
