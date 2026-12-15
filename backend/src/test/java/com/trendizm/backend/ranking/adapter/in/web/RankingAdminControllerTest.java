package com.trendizm.backend.ranking.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.ranking.application.dto.AdminRankingsCategoriesResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsLinkResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsLinkThumbnailResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsNewResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsTabsResponse;
import com.trendizm.backend.ranking.application.dto.command.RankingCategoryDraft;
import com.trendizm.backend.ranking.application.dto.RankingCategoryResponse;
import com.trendizm.backend.ranking.application.dto.command.RankingDraft;
import com.trendizm.backend.ranking.application.dto.command.RankingLinkDraft;
import com.trendizm.backend.ranking.application.dto.RankingsResponse;
import com.trendizm.backend.ranking.application.dto.RankingsTabsResponse.PlatformTab;
import com.trendizm.backend.ranking.application.dto.AdminRankingsServerResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsSnapshotsRankedResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsSnapshotsRankedResponse.FailedLink;
import com.trendizm.backend.ranking.application.dto.command.RankingImportRow;
import com.trendizm.backend.ranking.application.exception.RankingErrorCode;
import com.trendizm.backend.ranking.application.port.RankingEditService;
import com.trendizm.backend.ranking.application.port.RankingService;
import com.trendizm.backend.ranking.application.port.RankingThumbnailService;
import com.trendizm.backend.ranking.domain.enums.ThumbnailRefreshState;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(RankingAdminController.class)
@Import(SecurityConfig.class)
class RankingAdminControllerTest {

    private static final MediaType TEXT_CSV = MediaType.parseMediaType("text/csv");

    private static final String HEADER = "platform,category,ranking,keyword,count,related_posts,related_posts_author,"
            + "related_posts_title,collected_at,started_at\n";

    private static final SecurityMockMvcRequestPostProcessors.UserRequestPostProcessor ADMIN =
            user("admin").roles("ADMIN");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RankingService rankingService;

    @MockitoBean
    private RankingThumbnailService rankingThumbnailService;

    @MockitoBean
    private RankingEditService rankingEditService;


    @Test
    @DisplayName("관리자가 올린 CSV를 줄마다 읽어 넘긴다. BOM은 지우고, 따옴표 안의 줄바꿈·쉼표와 배열 안의 null도 읽는다")
    void 업로드() throws Exception {
        String csv = "\uFEFF" + HEADER
                // 2~3번째 줄: 키워드 칸 안에 줄바꿈. 4번째 줄: 빈 줄. 5번째 줄: 둘째 행
                // 제목 배열 안의 줄바꿈은 Python json.dumps처럼 \n으로 이스케이프한다 (JSON 문자열에는 줄바꿈을 그대로 쓸 수 없다)
                + "instagram,챌린지,1,\"copy\npaste\",18100,\"[\"\"Da0E9_oBZM-\"\", \"\"DZrXQRiSv6q\"\"]\","
                + "\"[\"\"user_a\"\", null]\",\"[\"\"첫 줄\\n둘째 줄\"\", \"\"제목, 쉼표\"\"]\",2026-11-23 12:16,2026-11-16 12:04:14\n"
                + "\n"
                + "instagram,밈,1,l을가져가,8230,\"[\"\"Dd9DDsuiq7u\"\"]\",[],,2026-11-23 12:16,2026-11-16 12:04:14\n";
        given(rankingService.importRankings(any())).willReturn(new AdminRankingsResponse.Import(
                LocalDateTime.of(2026, 11, 23, 12, 16), 2, 3, List.of(), List.of()));

        mockMvc.perform(upload(csv.getBytes(StandardCharsets.UTF_8)).with(ADMIN))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.collectedAt").value("2026-11-23T12:16:00"))
                .andExpect(jsonPath("$.savedRankingCount").value(2));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<RankingImportRow>> captor = ArgumentCaptor.forClass(List.class);
        verify(rankingService).importRankings(captor.capture());
        List<RankingImportRow> rows = captor.getValue();
        assertThat(rows).extracting(RankingImportRow::line).containsExactly(2, 5);
        RankingImportRow first = rows.getFirst();
        assertThat(first.platform()).isEqualTo("instagram");
        assertThat(first.category()).isEqualTo("챌린지");
        assertThat(first.keyword()).isEqualTo("copy\npaste");
        assertThat(first.postIds()).containsExactly("Da0E9_oBZM-", "DZrXQRiSv6q");
        assertThat(first.postAuthors()).containsExactly("user_a", null);
        assertThat(first.postTitles()).containsExactly("첫 줄\n둘째 줄", "제목, 쉼표");
        assertThat(first.collectedAt()).isEqualTo("2026-11-23 12:16");
        // 설명·게시일 열이 없는 CSV도 받는다(그 열을 넣기 전에 만든 파일)
        assertThat(first.postDescriptions()).isEmpty();
        assertThat(first.postPublishedAts()).isEmpty();
        RankingImportRow second = rows.get(1);
        assertThat(second.postAuthors()).isEmpty();
        assertThat(second.postTitles()).isEmpty();
    }

    @Test
    @DisplayName("설명·게시일 열(related_posts_description·related_posts_published_at)이 있으면 JSON 배열로 읽어 넘긴다")
    void 설명과_게시일_열() throws Exception {
        String csv = "platform,category,ranking,keyword,related_keywords,count,related_posts,related_posts_author,"
                + "related_posts_title,related_posts_description,related_posts_published_at,collected_at,started_at\n"
                + "instagram,챌린지,1,곶감,[],10,\"[\"\"Da0E9_oBZM-\"\", \"\"DZrXQRiSv6q\"\"]\",\"[null, null]\","
                + "\"[\"\"캡션\"\", \"\"구글 제목\"\"]\",\"[null, \"\"542 likes, 260 comments\"\"]\","
                + "\"[\"\"2026-11-20 09:15:30\"\", null]\",2026-12-01 11:43,2026-11-24 00:00:00\n";
        given(rankingService.importRankings(any())).willReturn(new AdminRankingsResponse.Import(
                LocalDateTime.of(2026, 12, 1, 11, 43), 1, 2, List.of(), List.of()));

        mockMvc.perform(upload(csv.getBytes(StandardCharsets.UTF_8)).with(ADMIN))
                .andExpect(status().isCreated());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<RankingImportRow>> captor = ArgumentCaptor.forClass(List.class);
        verify(rankingService).importRankings(captor.capture());
        RankingImportRow row = captor.getValue().getFirst();
        assertThat(row.postDescriptions()).containsExactly(null, "542 likes, 260 comments");
        assertThat(row.postPublishedAts()).containsExactly("2026-11-20 09:15:30", null);
    }

    @Test
    @DisplayName("쉼표만 있거나 공백뿐인 줄은 건너뛴다 (엑셀에서 저장하면 끝에 붙는 줄). 뒤 줄의 번호는 그대로다")
    void 쉼표만_있는_줄() throws Exception {
        String csv = HEADER
                + ",,,,,,,,,\n"
                + "instagram,챌린지,1,곶감,10,[],[],[],2026-11-23 12:16,\n"
                + " ,, ,,,,,,,\n"
                + ",,,\n"
                + ",,,,,,,,,\n";
        given(rankingService.importRankings(any())).willReturn(new AdminRankingsResponse.Import(
                LocalDateTime.of(2026, 11, 23, 12, 16), 1, 0, List.of(), List.of()));

        mockMvc.perform(upload(csv.getBytes(StandardCharsets.UTF_8)).with(ADMIN))
                .andExpect(status().isCreated());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<RankingImportRow>> captor = ArgumentCaptor.forClass(List.class);
        verify(rankingService).importRankings(captor.capture());
        assertThat(captor.getValue()).extracting(RankingImportRow::line, RankingImportRow::keyword)
                .containsExactly(tuple(3, "곶감"));
    }

    @Test
    @DisplayName("JSON 배열 칸을 따옴표로 감싸지 않아 CSV 문법이 틀리면 그 줄 번호로 400 RANKING_CSV_INVALID")
    void CSV_문법_오류() throws Exception {
        String csv = HEADER
                + "instagram,챌린지,1,곶감,10,\"[\"\"DfZfEqSzZKJ\"\"]\",[],[],2026-11-23 12:16,\n"
                + "instagram,챌린지,2,박스먹방,444,[\"\"DeOLrq_IAU1\"\",\"\"DeJPVa7h0JQ\"\"],[],[],2026-11-23 12:16,\n";

        mockMvc.perform(upload(csv.getBytes(StandardCharsets.UTF_8)).with(ADMIN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANKING_CSV_INVALID"))
                .andExpect(jsonPath("$.errors[0].field").value("3번째 줄"));

        verifyNoInteractions(rankingService);
    }

    @Test
    @DisplayName("열 개수가 헤더와 다른 줄과 JSON 배열이 아닌 칸은 모두 모아 알린다")
    void 열_오류() throws Exception {
        String csv = HEADER
                + "instagram,챌린지,1,곶감,10,[],[],[],2026-11-23 12:16\n"
                + "instagram,챌린지,2,박스먹방,444,Dd9DDsuiq7u,[],[],2026-11-23 12:16,\n";

        mockMvc.perform(upload(csv.getBytes(StandardCharsets.UTF_8)).with(ADMIN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[0].field").value("2번째 줄"))
                .andExpect(jsonPath("$.errors[1].field").value("3번째 줄"))
                .andExpect(jsonPath("$.errors[1].message").value(org.hamcrest.Matchers.startsWith("related_posts:")));

        verifyNoInteractions(rankingService);
    }

    @Test
    @DisplayName("헤더에 필요한 열이 없으면 400으로 없는 열을 알린다")
    void 헤더_오류() throws Exception {
        String csv = "platform,category,ranking,keyword,count,related_posts\n"
                + "instagram,챌린지,1,곶감,10,[]\n";

        mockMvc.perform(upload(csv.getBytes(StandardCharsets.UTF_8)).with(ADMIN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("1번째 줄"))
                .andExpect(jsonPath("$.errors[0].message").value(
                        "헤더에 없는 열이 있습니다: related_posts_author, related_posts_title, collected_at, started_at"));
    }

    @Test
    @DisplayName("UTF-8이 아닌 파일(엑셀 기본 CP949 등)은 400으로 거부한다")
    void UTF8이_아님() throws Exception {
        byte[] eucKr = (HEADER + "instagram,챌린지,1,곶감,10,[],[],[],2026-11-23 12:16,\n").getBytes(Charset.forName("EUC-KR"));

        mockMvc.perform(upload(eucKr).with(ADMIN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANKING_CSV_INVALID"))
                .andExpect(jsonPath("$.errors[0].message").value(org.hamcrest.Matchers.startsWith("UTF-8로 저장된 CSV가 아닙니다.")));

        verifyNoInteractions(rankingService);
    }

    @Test
    @DisplayName("5MB를 넘으면 413 RANKING_CSV_TOO_LARGE")
    void 너무_큼() throws Exception {
        byte[] body = new byte[RankingCsvReader.MAX_BYTES + 1];
        Arrays.fill(body, (byte) 'a');

        mockMvc.perform(upload(body).with(ADMIN))
                .andExpect(status().is(HttpStatus.CONTENT_TOO_LARGE.value()))
                .andExpect(jsonPath("$.code").value("RANKING_CSV_TOO_LARGE"));
    }

    @Test
    @DisplayName("text/csv가 아니면 415로 거부한다 (multipart 업로드도 받지 않는다)")
    void 다른_형식() throws Exception {
        mockMvc.perform(post("/api/admin/rankings").contentType(MediaType.APPLICATION_JSON).content("{}").with(ADMIN))
                .andExpect(status().isUnsupportedMediaType());
        mockMvc.perform(post("/api/admin/rankings").contentType(MediaType.MULTIPART_FORM_DATA).content("x").with(ADMIN))
                .andExpect(status().isUnsupportedMediaType());

        verifyNoInteractions(rankingService);
    }

    @Test
    @DisplayName("로그인하지 않으면 401, 관리자가 아니면 403")
    void 관리자만() throws Exception {
        byte[] body = HEADER.getBytes(StandardCharsets.UTF_8);

        mockMvc.perform(upload(body)).andExpect(status().isUnauthorized());
        mockMvc.perform(upload(body).with(user("member").roles("USER"))).andExpect(status().isForbidden());

        verifyNoInteractions(rankingService);
    }

    @Test
    @DisplayName("관리자 탭은 GET /tabs?platform=으로 받고(미분류 포함), 관리자만 볼 수 있다")
    void 관리자_탭() throws Exception {
        given(rankingService.getAdminTabs("instagram")).willReturn(new AdminRankingsTabsResponse(
                List.of(new PlatformTab("instagram", "Instagram")),
                List.of(new RankingCategoryResponse(1L, "challenge", "챌린지"),
                        new RankingCategoryResponse(9L, "uncategorized", "미분류"))));

        mockMvc.perform(get("/api/admin/rankings/tabs").param("platform", "instagram").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[1].slug").value("uncategorized"))
                .andExpect(jsonPath("$.categories[1].title").value("미분류"));
        mockMvc.perform(get("/api/admin/rankings/tabs").param("platform", "instagram")
                        .with(user("member").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("관리자 스냅샷은 GET /?platform=&category=로 받고(미분류 포함), 관리자만 볼 수 있다")
    void 관리자_스냅샷() throws Exception {
        given(rankingService.getAdminSnapshot("instagram", "uncategorized")).willReturn(new AdminRankingsResponse(
                "instagram", 9L, null, LocalDateTime.of(2026, 12, 1, 11, 43), List.of()));

        mockMvc.perform(get("/api/admin/rankings").param("platform", "instagram").param("category", "uncategorized")
                        .with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryId").value(9))
                .andExpect(jsonPath("$.collectedAt").value("2026-12-01T11:43:00"));
        mockMvc.perform(get("/api/admin/rankings").param("platform", "instagram").with(ADMIN))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/rankings").param("platform", "instagram").param("category", "uncategorized"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("서버의 최신 순위 CSV는 GET /server?platform=으로 받고, platform이 없으면 400 INVALID_INPUT")
    void 서버_CSV() throws Exception {
        given(rankingService.getServerCsv("instagram")).willReturn(new AdminRankingsServerResponse(
                "ranking_instagram_20261201_111323", "ranking_instagram.csv", "platform,category\n"));

        mockMvc.perform(get("/api/admin/rankings/server").param("platform", "instagram").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.folder").value("ranking_instagram_20261201_111323"))
                .andExpect(jsonPath("$.filename").value("ranking_instagram.csv"))
                .andExpect(jsonPath("$.csv").value("platform,category\n"));
        mockMvc.perform(get("/api/admin/rankings/server").with(ADMIN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mockMvc.perform(get("/api/admin/rankings/server").param("platform", "instagram")
                        .with(user("member").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("썸네일 갱신은 platform 쿼리로 플랫폼을 골라 본문 없이 부르고, 작업을 시작한 직후 상태를 202로 준다")
    void 썸네일_갱신_시작() throws Exception {
        given(rankingThumbnailService.startRefresh("instagram")).willReturn(new AdminRankingsSnapshotsRankedResponse(
                ThumbnailRefreshState.RUNNING, "instagram", Instant.parse("2026-12-01T05:00:00Z"), null,
                0, 0, 0, 0, 0, null, List.of()));

        mockMvc.perform(post("/api/admin/rankings/snapshots-ranked").param("platform", "instagram").with(ADMIN))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.state").value("RUNNING"))
                .andExpect(jsonPath("$.platform").value("instagram"))
                .andExpect(jsonPath("$.startedAt").value("2026-12-01T05:00:00Z"));
    }

    @Test
    @DisplayName("썸네일 갱신에 platform이 없으면 400 INVALID_INPUT")
    void 썸네일_갱신_플랫폼_없음() throws Exception {
        mockMvc.perform(post("/api/admin/rankings/snapshots-ranked").with(ADMIN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        verifyNoInteractions(rankingThumbnailService);
    }

    @Test
    @DisplayName("썸네일 갱신이 이미 진행 중이면 409 RANKING_THUMBNAIL_REFRESH_RUNNING")
    void 썸네일_갱신_중복_시작() throws Exception {
        given(rankingThumbnailService.startRefresh("instagram"))
                .willThrow(new BusinessException(RankingErrorCode.RANKING_THUMBNAIL_REFRESH_RUNNING));

        mockMvc.perform(post("/api/admin/rankings/snapshots-ranked").param("platform", "instagram").with(ADMIN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RANKING_THUMBNAIL_REFRESH_RUNNING"));
    }

    @Test
    @DisplayName("썸네일 갱신 상태는 GET으로 플랫폼마다의 목록을 받는다. 진행 중이면 단계(message)와 처리한 개수를 준다")
    void 썸네일_갱신_상태() throws Exception {
        given(rankingThumbnailService.getRefreshStatuses()).willReturn(List.of(new AdminRankingsSnapshotsRankedResponse(
                ThumbnailRefreshState.RUNNING, "instagram", Instant.parse("2026-12-01T05:00:00Z"), null,
                368, 120, 100, 18, 2, null,
                List.of(new FailedLink(7L, "instagram", "https://www.instagram.com/p/A1/")))));

        mockMvc.perform(get("/api/admin/rankings/snapshots-ranked").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].state").value("RUNNING"))
                .andExpect(jsonPath("$[0].platform").value("instagram"))
                .andExpect(jsonPath("$[0].targetCount").value(368))
                .andExpect(jsonPath("$[0].processedCount").value(120))
                .andExpect(jsonPath("$[0].updatedCount").value(100))
                .andExpect(jsonPath("$[0].skippedCount").value(18))
                .andExpect(jsonPath("$[0].failedCount").value(2))
                .andExpect(jsonPath("$[0].failed[0].linkId").value(7))
                .andExpect(jsonPath("$[0].failed[0].platform").value("instagram"));
    }

    @Test
    @DisplayName("썸네일 갱신 시작·상태 조회도 로그인하지 않으면 401, 관리자가 아니면 403")
    void 썸네일_갱신은_관리자만() throws Exception {
        mockMvc.perform(post("/api/admin/rankings/snapshots-ranked").param("platform", "instagram"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/rankings/snapshots-ranked").param("platform", "instagram")
                        .with(user("member").roles("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/rankings/snapshots-ranked")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/rankings/snapshots-ranked").with(user("member").roles("USER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(rankingThumbnailService);
    }

    @Test
    @DisplayName("카테고리 적용: platform 쿼리와 본문의 목록(순서대로, 새 것은 id 없음)을 넘기고 바뀐 관리자 탭을 준다")
    void 카테고리_적용() throws Exception {
        given(rankingService.saveCategories(any(), any(), anyBoolean())).willReturn(new AdminRankingsCategoriesResponse(
                List.of(new PlatformTab("youtube", "YouTube")),
                List.of(new RankingCategoryResponse(2L, "food", "맛집"), new RankingCategoryResponse(9L, "k-pop", "케이팝"))));

        mockMvc.perform(json(put("/api/admin/rankings/categories").param("platform", "youtube"),
                        "{\"categories\":[{\"id\":2,\"slug\":\"food\",\"title\":\"맛집\"},"
                                + "{\"slug\":\"k-pop\",\"title\":\"케이팝\"}]}").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[0].id").value(2))
                .andExpect(jsonPath("$.categories[1].slug").value("k-pop"));

        verify(rankingService).saveCategories("youtube", List.of(
                new RankingCategoryDraft(2L, "food", "맛집"), new RankingCategoryDraft(null, "k-pop", "케이팝")), false);
    }

    @Test
    @DisplayName("카테고리 적용: createUncategorized가 true면 미분류 만들기를 넘긴다")
    void 카테고리_적용_미분류_만들기() throws Exception {
        given(rankingService.saveCategories(any(), any(), anyBoolean())).willReturn(new AdminRankingsCategoriesResponse(List.of(), List.of()));

        mockMvc.perform(json(put("/api/admin/rankings/categories").param("platform", "x"),
                        "{\"categories\":[],\"createUncategorized\":true}").with(ADMIN))
                .andExpect(status().isOk());

        verify(rankingService).saveCategories("x", List.of(), true);
    }

    @Test
    @DisplayName("카테고리 적용: 개수에는 한도가 없어서 11개도 서비스로 넘긴다")
    void 카테고리_적용_개수_한도_없음() throws Exception {
        given(rankingService.saveCategories(any(), any(), anyBoolean())).willReturn(new AdminRankingsCategoriesResponse(List.of(), List.of()));
        String eleven = String.join(",", java.util.stream.IntStream.range(0, 11)
                .mapToObj(index -> "{\"slug\":\"c" + index + "\",\"title\":\"카테고리" + index + "\"}").toList());

        mockMvc.perform(json(put("/api/admin/rankings/categories").param("platform", "youtube"),
                        "{\"categories\":[" + eleven + "]}").with(ADMIN))
                .andExpect(status().isOk());

        verify(rankingService).saveCategories(eq("youtube"), argThat(categories -> categories.size() == 11), eq(false));
    }

    @Test
    @DisplayName("카테고리 적용: slug는 영문 소문자·숫자·하이픈만, 빈 값·제어 문자·30자 초과·platform 없음은 400")
    void 카테고리_적용_검증() throws Exception {
        String[] bodies = {
                "{}",
                "{\"categories\":[null]}",
                "{\"categories\":[{\"title\":\"맛집\"}]}",
                "{\"categories\":[{\"slug\":\"Food\",\"title\":\"맛집\"}]}",
                "{\"categories\":[{\"slug\":\"맛집\",\"title\":\"맛집\"}]}",
                "{\"categories\":[{\"slug\":\"-food\",\"title\":\"맛집\"}]}",
                "{\"categories\":[{\"slug\":\"fo--od\",\"title\":\"맛집\"}]}",
                "{\"categories\":[{\"slug\":\"fo od\",\"title\":\"맛집\"}]}",
                "{\"categories\":[{\"slug\":\"" + "a".repeat(31) + "\",\"title\":\"맛집\"}]}",
                "{\"categories\":[{\"slug\":\"food\",\"title\":\" \"}]}",
                "{\"categories\":[{\"slug\":\"food\",\"title\":\"\\u3164\"}]}",
                "{\"categories\":[{\"slug\":\"food\",\"title\":\"맛\\u0000집\"}]}",
                "{\"categories\":[{\"slug\":\"food\",\"title\":\"" + "가".repeat(31) + "\"}]}"};
        for (String body : bodies) {
            mockMvc.perform(json(put("/api/admin/rankings/categories").param("platform", "youtube"), body).with(ADMIN))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        mockMvc.perform(json(put("/api/admin/rankings/categories"), "{\"categories\":[]}").with(ADMIN))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(rankingService);
    }

    @Test
    @DisplayName("카테고리 적용: 서비스의 409(지울 카테고리에 순위 있음 등)는 그대로 알린다")
    void 카테고리_적용_실패() throws Exception {
        given(rankingService.saveCategories(any(), any(), anyBoolean())).willThrow(new BusinessException(
                RankingErrorCode.RANKING_CATEGORY_IN_USE, "저장된 순위가 있는 카테고리는 지울 수 없습니다: 맛집"));

        mockMvc.perform(json(put("/api/admin/rankings/categories").param("platform", "youtube"),
                        "{\"categories\":[]}").with(ADMIN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RANKING_CATEGORY_IN_USE"))
                .andExpect(jsonPath("$.message").value("저장된 순위가 있는 카테고리는 지울 수 없습니다: 맛집"));
    }

    @Test
    @DisplayName("카테고리 적용도 로그인하지 않으면 401, 관리자가 아니면 403")
    void 카테고리_적용은_관리자만() throws Exception {
        String body = "{\"categories\":[]}";
        mockMvc.perform(json(put("/api/admin/rankings/categories").param("platform", "youtube"), body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(json(put("/api/admin/rankings/categories").param("platform", "youtube"), body)
                        .with(user("member").roles("USER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(rankingService);
    }

    @Test
    @DisplayName("편집판 저장: platform·category 쿼리와 본문의 수집 시각, 순위 목록(순서가 순위, 새 것은 id 없음)을 넘긴다")
    void 편집판_저장() throws Exception {
        LocalDateTime collectedAt = LocalDateTime.of(2026, 12, 1, 11, 43, 5);
        given(rankingEditService.saveBoard(any(), any(), any(), any())).willReturn(AdminRankingsResponse.of(snapshot(collectedAt)));

        mockMvc.perform(json(put("/api/admin/rankings").param("platform", "youtube").param("category", "food"),
                        "{\"collectedAt\":\"2026-12-01T11:43:05\",\"rankings\":["
                                + "{\"id\":3,\"keyword\":\"두쫀쿠\",\"links\":[{\"id\":7,\"title\":\"첫 줄\\n둘째 줄\","
                                + "\"url\":\"https://www.youtube.com/watch?v=a\"},{\"url\":\"https://x.com/i/status/1\"}]},"
                                + "{\"keyword\":\"새 키워드\",\"links\":[]}]}").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.collectedAt").value("2026-12-01T11:43:05"));

        verify(rankingEditService).saveBoard("youtube", "food", collectedAt, List.of(
                new RankingDraft(3L, "두쫀쿠", List.of(
                        new RankingLinkDraft(7L, "첫 줄\n둘째 줄", "https://www.youtube.com/watch?v=a"),
                        new RankingLinkDraft(null, null, "https://x.com/i/status/1"))),
                new RankingDraft(null, "새 키워드", List.of())));
    }

    @Test
    @DisplayName("편집판 저장: 수집 시각·목록·링크 목록이 없거나, 키워드가 비었거나, 주소가 http(s)가 아니거나, 11개 이상이면 400")
    void 편집판_저장_검증() throws Exception {
        String eleven = String.join(",", java.util.stream.IntStream.range(0, 11)
                .mapToObj(index -> "{\"keyword\":\"k" + index + "\",\"links\":[]}").toList());
        String[] bodies = {
                "{\"rankings\":[]}",
                "{\"collectedAt\":\"2026-12-01T11:43:05\"}",
                "{\"collectedAt\":\"2026-12-01T11:43:05\",\"rankings\":[null]}",
                "{\"collectedAt\":\"2026-12-01T11:43:05\",\"rankings\":[" + eleven + "]}",
                "{\"collectedAt\":\"2026-12-01T11:43:05\",\"rankings\":[{\"keyword\":\"두쫀쿠\"}]}",
                "{\"collectedAt\":\"2026-12-01T11:43:05\",\"rankings\":[{\"keyword\":\" \",\"links\":[]}]}",
                "{\"collectedAt\":\"2026-12-01T11:43:05\",\"rankings\":[{\"keyword\":\"두\\u0000쫀쿠\",\"links\":[]}]}",
                "{\"collectedAt\":\"2026-12-01T11:43:05\",\"rankings\":[{\"keyword\":\"두쫀쿠\",\"links\":[null]}]}",
                "{\"collectedAt\":\"2026-12-01T11:43:05\",\"rankings\":[{\"keyword\":\"두쫀쿠\",\"links\":[{\"url\":\"javascript:alert(1)\"}]}]}",
                "{\"collectedAt\":\"2026-12-01T11:43:05\",\"rankings\":[{\"keyword\":\"두쫀쿠\",\"links\":[{\"url\":\"https://a.com/ b\"}]}]}",
                "{\"collectedAt\":\"2026-12-01T11:43:05\",\"rankings\":[{\"keyword\":\"두쫀쿠\",\"links\":[{\"url\":\" \"}]}]}",
                "{\"collectedAt\":\"2026-12-01T11:43:05\",\"rankings\":[{\"keyword\":\"두쫀쿠\",\"links\":"
                        + "[{\"title\":\"제\\u0000목\",\"url\":\"https://a.com/\"}]}]}"};
        for (String body : bodies) {
            mockMvc.perform(json(put("/api/admin/rankings").param("platform", "youtube").param("category", "food"), body)
                            .with(ADMIN))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        verifyNoInteractions(rankingEditService);
    }

    @Test
    @DisplayName("새 수집분: 순위 목록을 넘기고 201로 새 스냅샷을 준다. 빈 목록은 400")
    void 새_수집분() throws Exception {
        LocalDateTime collectedAt = LocalDateTime.of(2026, 12, 3, 15, 30, 12);
        given(rankingEditService.createSnapshot(any(), any(), any()))
                .willReturn(new AdminRankingsNewResponse("youtube", 2L, null, collectedAt, List.of()));

        mockMvc.perform(json(post("/api/admin/rankings/new").param("platform", "x").param("category", "meme"),
                        "{\"rankings\":[{\"keyword\":\"새 키워드\",\"links\":[{\"title\":\"제목\",\"url\":\"https://x.com/i/status/1\"}]}]}")
                        .with(ADMIN))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.collectedAt").value("2026-12-03T15:30:12"));
        mockMvc.perform(json(post("/api/admin/rankings/new").param("platform", "x").param("category", "meme"),
                        "{\"rankings\":[]}").with(ADMIN))
                .andExpect(status().isBadRequest());

        verify(rankingEditService).createSnapshot("x", "meme", List.of(new RankingDraft(null, "새 키워드",
                List.of(new RankingLinkDraft(null, "제목", "https://x.com/i/status/1")))));
    }

    @Test
    @DisplayName("링크 고치기: 제목·주소를 넘기고 바뀐 링크를 준다. 주소가 없거나 http(s)가 아니면 400")
    void 링크_고치기() throws Exception {
        given(rankingEditService.updateLink(any(), any(), any())).willReturn(
                new AdminRankingsLinkResponse(100L, "새 제목", "https://www.youtube.com/watch?v=b", null, null, null));

        mockMvc.perform(json(patch("/api/admin/rankings/links/100"),
                        "{\"title\":\"새 제목\",\"url\":\"https://www.youtube.com/watch?v=b\"}").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("새 제목"));
        for (String body : new String[] {"{\"title\":\"제목\"}", "{\"url\":\"ftp://a.com/\"}", "{\"url\":\"data:text/html,a\"}"}) {
            mockMvc.perform(json(patch("/api/admin/rankings/links/100"), body).with(ADMIN))
                    .andExpect(status().isBadRequest());
        }

        verify(rankingEditService).updateLink(100L, "새 제목", "https://www.youtube.com/watch?v=b");
    }

    @Test
    @DisplayName("썸네일 직접 올리기: 이미지 파일 내용 그대로와 Content-Type을 넘긴다. 이미지가 아닌 Content-Type은 415")
    void 썸네일_직접_올리기() throws Exception {
        byte[] image = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2};
        given(rankingThumbnailService.uploadThumbnail(any(), any(), any())).willReturn(new AdminRankingsLinkThumbnailResponse(
                100L, null, "https://www.instagram.com/p/A1/", "/images/thumbs/a.png", null, null));

        mockMvc.perform(put("/api/admin/rankings/links/100/thumbnail").contentType(MediaType.IMAGE_PNG).content(image)
                        .with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.thumbnailUrl").value("/images/thumbs/a.png"));
        mockMvc.perform(put("/api/admin/rankings/links/100/thumbnail").contentType(MediaType.TEXT_PLAIN).content(image)
                        .with(ADMIN))
                .andExpect(status().isUnsupportedMediaType());
        mockMvc.perform(put("/api/admin/rankings/links/100/thumbnail").contentType(MediaType.MULTIPART_FORM_DATA)
                        .content(image).with(ADMIN))
                .andExpect(status().isUnsupportedMediaType());

        // MockMvc는 Content-Type에 charset을 붙인다. 서비스(ImageType.detect)는 ; 앞만 본다
        verify(rankingThumbnailService).uploadThumbnail(eq(100L), startsWith("image/png"), aryEq(image));
    }

    @Test
    @DisplayName("썸네일 지우기: 링크 id를 넘기고 thumbnailUrl이 null인 링크를 준다. 없는 링크면 404")
    void 썸네일_지우기() throws Exception {
        given(rankingThumbnailService.deleteThumbnail(100L)).willReturn(new AdminRankingsLinkThumbnailResponse(
                100L, null, "https://www.instagram.com/p/A1/", null, null, null));
        given(rankingThumbnailService.deleteThumbnail(404L))
                .willThrow(new BusinessException(RankingErrorCode.RANKING_LINK_NOT_FOUND));

        mockMvc.perform(delete("/api/admin/rankings/links/100/thumbnail").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.thumbnailUrl").doesNotExist());
        mockMvc.perform(delete("/api/admin/rankings/links/404/thumbnail").with(ADMIN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RANKING_LINK_NOT_FOUND"));
    }

    @Test
    @DisplayName("편집판 저장·새 수집분·링크 고치기·썸네일 올리기·지우기도 로그인하지 않으면 401, 관리자가 아니면 403")
    void 편집은_관리자만() throws Exception {
        String board = "{\"collectedAt\":\"2026-12-01T11:43:05\",\"rankings\":[]}";
        MockHttpServletRequestBuilder[][] requests = {
                {json(put("/api/admin/rankings").param("platform", "youtube").param("category", "food"), board),
                        json(put("/api/admin/rankings").param("platform", "youtube").param("category", "food"), board)},
                {json(post("/api/admin/rankings/new").param("platform", "youtube").param("category", "food"), board),
                        json(post("/api/admin/rankings/new").param("platform", "youtube").param("category", "food"), board)},
                {json(patch("/api/admin/rankings/links/1"), "{\"url\":\"https://a.com/\"}"),
                        json(patch("/api/admin/rankings/links/1"), "{\"url\":\"https://a.com/\"}")},
                {put("/api/admin/rankings/links/1/thumbnail").contentType(MediaType.IMAGE_PNG).content(new byte[] {1}),
                        put("/api/admin/rankings/links/1/thumbnail").contentType(MediaType.IMAGE_PNG).content(new byte[] {1})},
                {delete("/api/admin/rankings/links/1/thumbnail"), delete("/api/admin/rankings/links/1/thumbnail")}};
        for (MockHttpServletRequestBuilder[] request : requests) {
            mockMvc.perform(request[0]).andExpect(status().isUnauthorized());
            mockMvc.perform(request[1].with(user("member").roles("USER"))).andExpect(status().isForbidden());
        }

        verifyNoInteractions(rankingEditService, rankingThumbnailService);
    }

    private static RankingsResponse snapshot(LocalDateTime collectedAt) {
        return new RankingsResponse("youtube", 2L, null, collectedAt, List.of());
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static MockHttpServletRequestBuilder upload(byte[] body) {
        return post("/api/admin/rankings").contentType(TEXT_CSV).content(body);
    }
}
