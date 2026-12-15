package com.trendizm.backend.ranking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.web.SafeHttpClient;
import com.trendizm.backend.global.web.SafeHttpClient.Fetched;
import com.trendizm.backend.global.web.SafeHttpClient.Response;
import com.trendizm.backend.ranking.application.dto.AdminRankingsLinkThumbnailResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsSnapshotsRankedResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsSnapshotsRankedResponse.FailedLink;
import com.trendizm.backend.ranking.application.dto.RankingLinkResponse;
import com.trendizm.backend.ranking.application.exception.RankingErrorCode;
import com.trendizm.backend.ranking.application.port.RankingThumbnailService;
import com.trendizm.backend.ranking.application.port.out.RankingLinkRepository;
import com.trendizm.backend.ranking.application.port.out.RankingRepository;
import com.trendizm.backend.ranking.application.port.out.RankingTabRepository;
import com.trendizm.backend.ranking.application.port.out.external.LinkThumbnailPipeline;
import com.trendizm.backend.ranking.domain.entity.TrendRanking;
import com.trendizm.backend.ranking.domain.entity.TrendRankingCategory;
import com.trendizm.backend.ranking.domain.entity.TrendRankingLink;
import com.trendizm.backend.ranking.domain.enums.Platform;
import com.trendizm.backend.ranking.domain.enums.ThumbnailRefreshState;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

/**
 * 외부 접속(SafeHttpClient: 이미지)과 Instagram 썸네일 파이프라인(LinkThumbnailPipeline: Python·외부 API)은
 * 목으로 바꾼다. 실제 사이트와 외부 API에는 접속하지 않는다. 파이프라인 실행은 PythonLinkThumbnailPipelineTest에서 따로 검사한다.
 * 이미지는 받은 주소를 담은 가짜 JPEG(앞 3바이트만 JPEG)다. 업로드 이미지 폴더는 임시 폴더로 바꾼다.
 * 갱신은 서비스의 작업 스레드에서 돌므로 @Transactional을 붙이지 않고(테스트 트랜잭션의 데이터는 다른 스레드에서 보이지 않는다)
 * 작업이 끝나기를 기다린 뒤 검사하고, 테스트가 끝나면 테이블을 비운다.
 */
@SpringBootTest
@Sql(statements = {"DELETE FROM trend_ranking_links", "DELETE FROM trend_rankings", "DELETE FROM trend_ranking_categories"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class RankingThumbnailServiceTest {

    @TempDir
    static Path uploadRoot;

    @DynamicPropertySource
    static void uploadDirectory(DynamicPropertyRegistry registry) {
        registry.add("trendizm.upload.image.dir", () -> uploadRoot.resolve("images").toString());
    }

    private static final LocalDateTime OLD_COLLECTED_AT = LocalDateTime.of(2026, 11, 23, 12, 0);
    private static final LocalDateTime LATEST_COLLECTED_AT = LocalDateTime.of(2026, 12, 1, 11, 0);

    /** Platform.instagram.getSnapshotPipeline(). 상태 message에 보인다 */
    private static final String INSTAGRAM_PIPELINE = "instagram_ranking_links_snapshots.py";

    private static final String POST_A = "https://www.instagram.com/p/A1/";
    private static final String POST_NO_IMAGE = "https://www.instagram.com/p/B2/";
    private static final String POST_NOT_IMAGE = "https://www.instagram.com/p/C3/";
    private static final String POST_RANK_2 = "https://www.instagram.com/p/F6/";
    private static final String POST_MEME = "https://www.instagram.com/p/G7/";
    private static final String POST_RANK_11 = "https://www.instagram.com/p/D4/";
    private static final String POST_OLD = "https://www.instagram.com/p/E5/";
    /** 다른 플랫폼의 링크. YouTube는 파이프라인이 있어서 YouTube를 고를 때만 찾고, X는 파이프라인이 없어 찾지 않는다 */
    private static final String VIDEO = "https://www.youtube.com/watch?v=abc_-1";
    private static final String X_POST = "https://x.com/i/status/1861234567890";
    private static final String EXPIRED = "https://cdn.example.com/expired.jpg";

    private static final String IMAGE_A = "https://cdn.example.com/a.jpg";
    private static final String IMAGE_RANK_2 = "https://cdn.example.com/f.jpg";
    private static final String IMAGE_MEME = "https://cdn.example.com/g.jpg";
    /** 파이프라인이 주지만 받아 보면 HTML인 주소 */
    private static final String NOT_IMAGE = "https://cdn.example.com/not-image";

    /** 가짜 Instagram 파이프라인이 아는 게시물 → 이미지 주소. POST_NO_IMAGE는 없다(삭제·비공개 게시물처럼) */
    private static final Map<String, String> INSTAGRAM_IMAGES = Map.of(
            POST_A, IMAGE_A,
            POST_NOT_IMAGE, NOT_IMAGE,
            POST_RANK_2, IMAGE_RANK_2,
            POST_MEME, IMAGE_MEME,
            POST_RANK_11, "https://cdn.example.com/d.jpg",
            POST_OLD, "https://cdn.example.com/e.jpg");

    /** instagram·challenge 1위 → 2위 → meme 1위 순서로, 같은 게시물(POST_A)은 한 번만 */
    private static final List<String> INSTAGRAM_POSTS = List.of(POST_A, POST_NO_IMAGE, POST_NOT_IMAGE, POST_RANK_2, POST_MEME);

    @Autowired
    private RankingThumbnailService thumbnailService;

    @Autowired
    private RankingRepository rankingRepository;

    @Autowired
    private RankingTabRepository tabRepository;

    @Autowired
    private RankingLinkRepository linkRepository;

    @MockitoBean
    private SafeHttpClient httpClient;

    @MockitoBean
    private LinkThumbnailPipeline pipeline;

    private TrendRankingLink postA;
    private TrendRankingLink postASecond;
    private TrendRankingLink rank2Post;
    private TrendRankingLink memePost;
    private TrendRankingLink noImage;
    private TrendRankingLink notImage;
    private TrendRankingLink rank11;
    private TrendRankingLink old;
    private TrendRankingLink video;
    private TrendRankingLink xPost;
    private TrendRankingLink uncategorized;
    /** instagram·challenge 최신 스냅샷 10위(링크 없음) */
    private Long rank10Id;

    /**
     * instagram·challenge 최신 스냅샷은 1~11위. 1위에 링크 3개(이미지 있음, 파이프라인 결과에 없음, 받은 것이 이미지가 아님),
     * 2위에 1위와 같은 게시물과 새 게시물, 11위에도 링크가 있다. instagram·meme 1위에 링크 하나.
     * 같은 카테고리의 예전 스냅샷과 미분류에도 링크가 있다.
     * 다른 플랫폼 youtube·meme(파이프라인 있음), x·meme(파이프라인 없음) 최신 스냅샷 1위에도 링크가 있다.
     * 찾지 못할 링크에는 예전 썸네일 주소(EXPIRED)를 넣어 둔다. 테스트가 끝나면 @Sql이 지운다
     */
    @BeforeEach
    void setUp() {
        Long challengeId = tabRepository.save(TrendRankingCategory.create(Platform.instagram, "challenge", "챌린지")).getId();
        Long memeId = tabRepository.save(TrendRankingCategory.create(Platform.instagram, "meme", "밈")).getId();
        Long uncategorizedId = tabRepository.save(TrendRankingCategory.create(Platform.instagram, "uncategorized", "미분류")).getId();

        // 순서 검사용: 저장 순서(id)와 처리 순서가 다르도록 meme 링크를 먼저, challenge 1위 링크는 sortOrder 역순으로 저장한다
        Long memeRanking = rankingRepository.save(TrendRanking.create(memeId, Platform.instagram, 1, "밈 키워드",
                null, LATEST_COLLECTED_AT)).getId();
        memePost = link(memeRanking, POST_MEME, null, 0);

        Long[] latest = new Long[12];
        for (int rank = 1; rank <= 11; rank++) {
            latest[rank] = rankingRepository.save(TrendRanking.create(challengeId, Platform.instagram, rank,
                    "키워드 " + rank, null, LATEST_COLLECTED_AT)).getId();
        }
        notImage = link(latest[1], POST_NOT_IMAGE, EXPIRED, 2);
        noImage = link(latest[1], POST_NO_IMAGE, EXPIRED, 1);
        postA = link(latest[1], POST_A, null, 0);
        rank2Post = link(latest[2], POST_RANK_2, null, 1);
        postASecond = link(latest[2], POST_A, null, 0);
        rank11 = link(latest[11], POST_RANK_11, null, 0);
        rank10Id = latest[10];

        Long oldRanking = rankingRepository.save(TrendRanking.create(challengeId, Platform.instagram, 1, "예전 키워드",
                null, OLD_COLLECTED_AT)).getId();
        old = link(oldRanking, POST_OLD, EXPIRED, 0);

        Long videoRanking = rankingRepository.save(TrendRanking.create(memeId, Platform.youtube, 1, "영상 키워드",
                null, LATEST_COLLECTED_AT)).getId();
        video = link(videoRanking, VIDEO, null, 0);

        Long xRanking = rankingRepository.save(TrendRanking.create(memeId, Platform.x, 1, "엑스 키워드",
                null, LATEST_COLLECTED_AT)).getId();
        xPost = link(xRanking, X_POST, null, 0);

        Long uncategorizedRanking = rankingRepository.save(TrendRanking.create(uncategorizedId, Platform.instagram, 1,
                "미분류 키워드", null, LATEST_COLLECTED_AT)).getId();
        uncategorized = link(uncategorizedRanking, POST_A, null, 0);

        // 파이프라인은 받은 주소 중 아는 게시물의 이미지 주소만 준다
        given(pipeline.findImageUrls(eq(Platform.instagram), anyList())).willAnswer(invocation -> {
            List<String> postUrls = invocation.getArgument(1);
            Map<String, String> found = new LinkedHashMap<>();
            postUrls.stream().filter(INSTAGRAM_IMAGES::containsKey).forEach(url -> found.put(url, INSTAGRAM_IMAGES.get(url)));
            return found;
        });
        // 이미지는 어느 주소든 그 주소를 담은 가짜 JPEG를 준다. NOT_IMAGE만 HTML을 준다
        given(httpClient.fetch(anyString(), anyString(), anyInt()))
                .willAnswer(invocation -> image(invocation.getArgument(0)));
        given(httpClient.fetch(eq(NOT_IMAGE), anyString(), anyInt())).willReturn(new Response(200,
                new Fetched(URI.create(NOT_IMAGE), "text/html", "<html></html>".getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    @DisplayName("최신 스냅샷 1~10위 Instagram 링크의 이미지를 받아 thumbs에 저장하고 파일명을 thumbnail에 넣는다")
    void 화면에_나오는_링크만_저장() throws IOException {
        AdminRankingsSnapshotsRankedResponse result = runAndWait();

        assertThat(result.state()).isEqualTo(ThumbnailRefreshState.COMPLETED);
        assertThat(result.platform()).isEqualTo("instagram");
        assertThat(result.finishedAt()).isNotNull();
        assertThat(result.message()).isNull();
        assertThat(result.targetCount()).isEqualTo(6);
        assertThat(result.processedCount()).isEqualTo(6);
        assertThat(result.updatedCount()).isEqualTo(4);
        assertThat(result.skippedCount()).isZero();

        // 파일명: 수집일-수집 시각-플랫폼-카테고리-키워드(공백은 _)-표시 순서(sortOrder + 1, 두 자리)
        assertStored(postA, "20261201-110000-instagram-challenge-키워드_1-01.jpg", IMAGE_A);
        assertStored(rank2Post, "20261201-110000-instagram-challenge-키워드_2-02.jpg", IMAGE_RANK_2);
        assertStored(memePost, "20261201-110000-instagram-meme-밈_키워드-01.jpg", IMAGE_MEME);

        // 11위, 예전 스냅샷, 미분류는 화면에 나오지 않으므로 그대로다
        assertThat(thumbnailOf(rank11)).isNull();
        assertThat(thumbnailOf(old)).isEqualTo(EXPIRED);
        assertThat(thumbnailOf(uncategorized)).isNull();
    }

    @Test
    @DisplayName("대상은 순위 번호 1~10이다. 10위가 비어 있으면(편집판에서 비워 둠) 11위는 앞에서 10번째여도 받지 않는다")
    void 빈_10위() {
        rankingRepository.delete(rankingRepository.findById(rank10Id).orElseThrow());

        AdminRankingsSnapshotsRankedResponse result = runAndWait();

        assertThat(result.targetCount()).isEqualTo(6);
        assertThat(thumbnailOf(rank11)).isNull();
        verify(pipeline).findImageUrls(Platform.instagram, INSTAGRAM_POSTS);
    }

    @Test
    @DisplayName("고른 플랫폼(instagram)의 링크만 하고, 다른 플랫폼(YouTube·X)의 링크는 그대로 두고 접속하지 않는다")
    void 고른_플랫폼만() {
        runAndWait();

        assertThat(thumbnailOf(video)).isNull();
        assertThat(thumbnailOf(xPost)).isNull();
        verify(pipeline, never()).findImageUrls(eq(Platform.youtube), anyList());
        verify(pipeline, never()).findImageUrls(eq(Platform.x), anyList());
        verify(httpClient, never()).fetch(startsWith("https://i.ytimg.com/"), anyString(), anyInt());
    }

    @Test
    @DisplayName("없는 플랫폼이면 404 RANKING_PLATFORM_NOT_FOUND, 파이프라인이 없는 플랫폼이면 400 RANKING_THUMBNAIL_PIPELINE_UNSUPPORTED")
    void 시작할_수_없는_플랫폼() {
        assertThatThrownBy(() -> thumbnailService.startRefresh("naver"))
                .isInstanceOfSatisfying(BusinessException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(RankingErrorCode.RANKING_PLATFORM_NOT_FOUND));
        assertThatThrownBy(() -> thumbnailService.startRefresh("x"))
                .isInstanceOfSatisfying(BusinessException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(RankingErrorCode.RANKING_THUMBNAIL_PIPELINE_UNSUPPORTED));

        // 시작하지 않았으니 상태는 그대로고 파이프라인도 부르지 않는다
        assertThat(instagramStatus().state().isActive()).isFalse();
        verify(pipeline, never()).findImageUrls(any(), anyList());
    }

    @Test
    @DisplayName("상태는 썸네일 파이프라인이 있는 플랫폼마다 하나씩 준다(지금은 youtube·instagram·tiktok, 탭 순서). 작업 결과는 그 플랫폼의 상태에 남는다")
    void 플랫폼별_상태() {
        assertThat(thumbnailService.getRefreshStatuses())
                .extracting(AdminRankingsSnapshotsRankedResponse::platform)
                .containsExactly("youtube", "instagram", "tiktok");

        runAndWait();

        assertThat(instagramStatus().state()).isEqualTo(ThumbnailRefreshState.COMPLETED);
        assertThat(instagramStatus().updatedCount()).isEqualTo(4);
    }

    @Test
    @DisplayName("YouTube를 고르면 YouTube 파이프라인에 영상 주소를 넘기고, 받은 썸네일을 youtube 이름으로 저장한다. Instagram 링크는 그대로다")
    void 유튜브() throws IOException {
        String videoImage = "https://i.ytimg.com/vi/abc_-1/maxresdefault.jpg";
        given(pipeline.findImageUrls(eq(Platform.youtube), anyList())).willReturn(Map.of(VIDEO, videoImage));

        thumbnailService.startRefresh("youtube");
        AdminRankingsSnapshotsRankedResponse result = awaitFinished("youtube");

        assertThat(result.state()).isEqualTo(ThumbnailRefreshState.COMPLETED);
        assertThat(result.targetCount()).isEqualTo(1);
        assertThat(result.updatedCount()).isEqualTo(1);
        verify(pipeline).findImageUrls(Platform.youtube, List.of(VIDEO));
        verify(pipeline, never()).findImageUrls(eq(Platform.instagram), anyList());
        assertStored(video, "20261201-110000-youtube-meme-영상_키워드-01.jpg", videoImage);
        assertThat(thumbnailOf(postA)).isNull();
        assertThat(thumbnailOf(xPost)).isNull();
    }

    @Test
    @DisplayName("Instagram은 파이프라인을 한 번 실행해 게시물 주소를 한 번씩 넘기고, 게시물 페이지에는 접속하지 않는다")
    void 파이프라인은_한_번() throws IOException {
        runAndWait();

        verify(pipeline, times(1)).findImageUrls(any(), anyList());
        verify(pipeline).findImageUrls(Platform.instagram, INSTAGRAM_POSTS);
        verify(httpClient, never()).fetchHtml(anyString(), anyInt());
        // 같은 게시물이 여러 순위에 걸려 있으면 이미지도 한 번만 받고, 그 링크의 파일명으로 복사한다
        verify(httpClient, times(1)).fetch(eq(IMAGE_A), anyString(), anyInt());
        assertStored(postASecond, "20261201-110000-instagram-challenge-키워드_2-01.jpg", IMAGE_A);
    }

    @Test
    @DisplayName("파이프라인 결과에 없거나 받은 것이 이미지가 아니면 thumbnail을 그대로 두고 failed로 알린다")
    void 실패한_링크는_그대로() {
        AdminRankingsSnapshotsRankedResponse result = runAndWait();

        assertThat(result.failedCount()).isEqualTo(2);
        assertThat(result.failed()).containsExactlyInAnyOrder(
                new FailedLink(noImage.getId(), "instagram", POST_NO_IMAGE),
                new FailedLink(notImage.getId(), "instagram", POST_NOT_IMAGE));
        assertThat(thumbnailOf(noImage)).isEqualTo(EXPIRED);
        assertThat(thumbnailOf(notImage)).isEqualTo(EXPIRED);
    }

    @Test
    @DisplayName("이미지를 받지 못하면(429 등) 기다리지 않고 failed로 두고 다음 링크로 넘어간다")
    void 이미지를_받지_못하면_실패() throws IOException {
        given(httpClient.fetch(eq(IMAGE_RANK_2), anyString(), anyInt())).willReturn(new Response(429, null));

        AdminRankingsSnapshotsRankedResponse result = runAndWait();

        assertThat(result.state()).isEqualTo(ThumbnailRefreshState.COMPLETED);
        assertThat(result.failed()).extracting(FailedLink::linkId).contains(rank2Post.getId());
        verify(httpClient, times(1)).fetch(eq(IMAGE_RANK_2), anyString(), anyInt());
        assertThat(thumbnailOf(rank2Post)).isNull();
        assertStored(memePost, "20261201-110000-instagram-meme-밈_키워드-01.jpg", IMAGE_MEME);
    }

    @Test
    @DisplayName("파이프라인이 실패하면 그 플랫폼의 링크는 모두 failed로 두고, 끝났을 때 message로 알린다")
    void 파이프라인_실패() {
        given(pipeline.findImageUrls(eq(Platform.instagram), anyList()))
                .willThrow(new IllegalStateException("썸네일 파이프라인이 실패했습니다(종료 코드 1)"));

        AdminRankingsSnapshotsRankedResponse result = runAndWait();

        assertThat(result.state()).isEqualTo(ThumbnailRefreshState.COMPLETED);
        assertThat(result.message()).contains(INSTAGRAM_PIPELINE, "종료 코드 1");
        assertThat(result.processedCount()).isEqualTo(6);
        assertThat(result.updatedCount()).isZero();
        assertThat(result.failed()).extracting(FailedLink::linkId).containsExactlyInAnyOrder(postA.getId(),
                noImage.getId(), notImage.getId(), postASecond.getId(), rank2Post.getId(), memePost.getId());
        assertThat(thumbnailOf(noImage)).isEqualTo(EXPIRED);
        assertThat(thumbnailOf(postA)).isNull();
    }

    @Test
    @DisplayName("이미 저장한 파일이 있는 링크는 건너뛰고(파이프라인에도 넘기지 않는다), 파일명만 있고 파일이 없으면 다시 받는다")
    void 저장한_파일이_있으면_건너뜀() throws IOException {
        Path thumbs = uploadRoot.resolve("images/thumbs");
        Files.write(thumbs.resolve("20261201-110000-instagram-meme-밈_키워드-01.jpg"), new byte[] {1});
        changeThumbnail(memePost, "20261201-110000-instagram-meme-밈_키워드-01.jpg");
        changeThumbnail(rank2Post, "20261201-110000-instagram-challenge-지워진_파일-02.jpg");

        AdminRankingsSnapshotsRankedResponse result = runAndWait();

        assertThat(result.skippedCount()).isEqualTo(1);
        assertThat(result.updatedCount()).isEqualTo(3);
        assertThat(result.processedCount()).isEqualTo(6);
        verify(pipeline).findImageUrls(Platform.instagram, List.of(POST_A, POST_NO_IMAGE, POST_NOT_IMAGE, POST_RANK_2));
        verify(httpClient, never()).fetch(eq(IMAGE_MEME), anyString(), anyInt());
        assertThat(Files.readAllBytes(thumbs.resolve("20261201-110000-instagram-meme-밈_키워드-01.jpg"))).containsExactly(1);
        assertStored(rank2Post, "20261201-110000-instagram-challenge-키워드_2-02.jpg", IMAGE_RANK_2);
    }

    @Test
    @DisplayName("파이프라인을 먼저 실행하고, 카테고리(id 순) → 순위(1위부터) → 링크(sortOrder 순)로 이미지를 받는다. 저장 순서와 관계없다")
    void 처리_순서() {
        runAndWait();

        InOrder inOrder = inOrder(httpClient, pipeline);
        inOrder.verify(pipeline).findImageUrls(Platform.instagram, INSTAGRAM_POSTS);
        for (String image : List.of(IMAGE_A, NOT_IMAGE, IMAGE_RANK_2, IMAGE_MEME)) {
            inOrder.verify(httpClient).fetch(eq(image), anyString(), anyInt());
        }
    }

    @Test
    @DisplayName("진행 중에 다시 시작하면 409 RANKING_THUMBNAIL_REFRESH_RUNNING. 파이프라인 실행 중에는 message에 단계가 보인다")
    void 진행_중에는_다시_시작하지_않음() throws InterruptedException {
        CountDownLatch pipelineStarted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        given(pipeline.findImageUrls(eq(Platform.instagram), anyList())).willAnswer(invocation -> {
            pipelineStarted.countDown();
            release.await(5, TimeUnit.SECONDS);
            return Map.of(POST_A, IMAGE_A);
        });
        try {
            AdminRankingsSnapshotsRankedResponse started = thumbnailService.startRefresh("instagram");
            assertThat(started.state()).isEqualTo(ThumbnailRefreshState.RUNNING);
            assertThat(started.startedAt()).isNotNull();

            assertThat(pipelineStarted.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(instagramStatus().message())
                    .isEqualTo("Instagram 게시물 5건의 이미지 주소를 찾는 중입니다(" + INSTAGRAM_PIPELINE + ").");
            assertThatThrownBy(() -> thumbnailService.startRefresh("instagram"))
                    .isInstanceOfSatisfying(BusinessException.class, e ->
                            assertThat(e.getErrorCode()).isEqualTo(RankingErrorCode.RANKING_THUMBNAIL_REFRESH_RUNNING));
        } finally {
            release.countDown();
        }
        assertThat(awaitFinished().state()).isEqualTo(ThumbnailRefreshState.COMPLETED);
    }

    @Test
    @DisplayName("직접 올리기: 링크 id와 올린 시각을 붙인 이름으로 thumbs에 저장하고, 썸네일 받아오기는 그 링크를 건너뛴다")
    void 직접_올리기() throws IOException {
        byte[] png = png();

        AdminRankingsLinkThumbnailResponse uploaded = thumbnailService.uploadThumbnail(memePost.getId(), "image/png", png);

        String filename = thumbnailOf(memePost);
        assertThat(filename).matches("20261201-110000-instagram-meme-밈_키워드-01-L" + memePost.getId() + "-\\d{14}\\.png");
        assertThat(uploaded.thumbnailUrl()).isEqualTo(RankingLinkResponse.from(linkRepository.findById(memePost.getId())
                .orElseThrow()).thumbnailUrl());
        assertThat(Files.readAllBytes(uploadRoot.resolve("images/thumbs").resolve(filename))).isEqualTo(png);

        AdminRankingsSnapshotsRankedResponse result = runAndWait();

        assertThat(result.skippedCount()).isEqualTo(1);
        verify(pipeline).findImageUrls(Platform.instagram, List.of(POST_A, POST_NO_IMAGE, POST_NOT_IMAGE, POST_RANK_2));
        assertThat(thumbnailOf(memePost)).isEqualTo(filename);
    }

    @Test
    @DisplayName("직접 올리기: jpg·png·webp·gif가 아니거나 Content-Type과 내용이 다르면 400, 5MB를 넘으면 413, 없는 링크면 404")
    void 직접_올리기_실패() {
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes(StandardCharsets.UTF_8);
        assertErrorCode(() -> thumbnailService.uploadThumbnail(memePost.getId(), "image/svg+xml", svg),
                RankingErrorCode.RANKING_THUMBNAIL_INVALID);
        assertErrorCode(() -> thumbnailService.uploadThumbnail(memePost.getId(), "image/jpeg", png()),
                RankingErrorCode.RANKING_THUMBNAIL_INVALID);
        byte[] large = Arrays.copyOf(png(), 5 * 1024 * 1024 + 1);
        assertErrorCode(() -> thumbnailService.uploadThumbnail(memePost.getId(), "image/png", large),
                RankingErrorCode.RANKING_THUMBNAIL_TOO_LARGE);
        assertErrorCode(() -> thumbnailService.uploadThumbnail(-1L, "image/png", png()),
                RankingErrorCode.RANKING_LINK_NOT_FOUND);

        assertThat(thumbnailOf(memePost)).isNull();
    }

    @Test
    @DisplayName("지우기: thumbnail을 비우고 thumbs의 그 파일도 지운다. 같은 폴더의 다른 링크 파일은 그대로다")
    void 지우기() throws IOException {
        Path thumbs = uploadRoot.resolve("images/thumbs");
        thumbnailService.uploadThumbnail(memePost.getId(), "image/png", png());
        String filename = thumbnailOf(memePost);
        Files.write(thumbs.resolve("20261201-110000-instagram-challenge-키워드_1-01.jpg"), new byte[] {1});
        changeThumbnail(postA, "20261201-110000-instagram-challenge-키워드_1-01.jpg");

        AdminRankingsLinkThumbnailResponse deleted = thumbnailService.deleteThumbnail(memePost.getId());

        assertThat(deleted.thumbnailUrl()).isNull();
        assertThat(thumbnailOf(memePost)).isNull();
        assertThat(thumbs.resolve(filename)).doesNotExist();
        assertThat(thumbnailOf(postA)).isEqualTo("20261201-110000-instagram-challenge-키워드_1-01.jpg");
        assertThat(thumbs.resolve("20261201-110000-instagram-challenge-키워드_1-01.jpg")).exists();
    }

    @Test
    @DisplayName("지우기: 예전 썸네일 주소(CDN)는 값만 지운다. 파일명만 있고 파일이 없거나 썸네일이 없어도 그대로 성공한다")
    void 지우기_파일이_없을_때() {
        assertThat(thumbnailService.deleteThumbnail(noImage.getId()).thumbnailUrl()).isNull();
        assertThat(thumbnailOf(noImage)).isNull();

        changeThumbnail(postA, "20261201-110000-instagram-challenge-키워드_1-01.jpg");
        assertThat(thumbnailService.deleteThumbnail(postA.getId()).thumbnailUrl()).isNull();
        assertThat(thumbnailOf(postA)).isNull();

        assertThat(thumbnailService.deleteThumbnail(memePost.getId()).thumbnailUrl()).isNull();
    }

    @Test
    @DisplayName("지우기: 없는 링크면 404 RANKING_LINK_NOT_FOUND")
    void 지우기_없는_링크() {
        assertErrorCode(() -> thumbnailService.deleteThumbnail(-1L), RankingErrorCode.RANKING_LINK_NOT_FOUND);
    }

    @Test
    @DisplayName("편집판에서 순서를 바꿔 이 링크의 파일명을 다른 링크가 쓰고 있으면, 링크 id를 붙인 이름으로 저장하고 그 파일은 그대로 둔다")
    void 파일명이_겹치면_링크_id를_붙인다() throws IOException {
        // 2위의 두 링크 순서를 바꾼 상태: rank2Post(지금 2번째)가 1번째일 때 받은 파일을 가지고 있다
        Path thumbs = uploadRoot.resolve("images/thumbs");
        Files.write(thumbs.resolve("20261201-110000-instagram-challenge-키워드_2-01.jpg"), new byte[] {1});
        changeThumbnail(rank2Post, "20261201-110000-instagram-challenge-키워드_2-01.jpg");

        runAndWait();

        assertStored(postASecond, "20261201-110000-instagram-challenge-키워드_2-01-L" + postASecond.getId() + ".jpg", IMAGE_A);
        assertThat(thumbnailOf(rank2Post)).isEqualTo("20261201-110000-instagram-challenge-키워드_2-01.jpg");
        assertThat(Files.readAllBytes(thumbs.resolve("20261201-110000-instagram-challenge-키워드_2-01.jpg"))).containsExactly(1);
    }

    @Test
    @DisplayName("썸네일 받아오기 중에 직접 올린 썸네일은 덮어쓰지 않고 skipped로 센다")
    void 받아오는_중에_올린_썸네일은_그대로() throws InterruptedException {
        CountDownLatch pipelineStarted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        given(pipeline.findImageUrls(eq(Platform.instagram), anyList())).willAnswer(invocation -> {
            pipelineStarted.countDown();
            release.await(5, TimeUnit.SECONDS);
            return INSTAGRAM_IMAGES;
        });
        String filename;
        try {
            thumbnailService.startRefresh("instagram");
            assertThat(pipelineStarted.await(5, TimeUnit.SECONDS)).isTrue();
            thumbnailService.uploadThumbnail(memePost.getId(), "image/png", png());
            filename = thumbnailOf(memePost);
        } finally {
            release.countDown();
        }

        AdminRankingsSnapshotsRankedResponse result = awaitFinished();

        assertThat(result.skippedCount()).isEqualTo(1);
        assertThat(result.updatedCount()).isEqualTo(3);
        assertThat(thumbnailOf(memePost)).isEqualTo(filename).contains("-L" + memePost.getId() + "-");
    }

    /** 갱신을 시작하고 끝날 때까지 기다린 뒤 마지막 상태를 준다 */
    private AdminRankingsSnapshotsRankedResponse runAndWait() {
        thumbnailService.startRefresh("instagram");
        return awaitFinished();
    }

    private AdminRankingsSnapshotsRankedResponse awaitFinished() {
        return awaitFinished("instagram");
    }

    private AdminRankingsSnapshotsRankedResponse awaitFinished(String platform) {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        AdminRankingsSnapshotsRankedResponse status = status(platform);
        while (status.state().isActive()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("썸네일 갱신이 10초 안에 끝나지 않았습니다: " + status);
            }
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
            status = status(platform);
        }
        return status;
    }

    /** 플랫폼별 상태 중 instagram의 것 */
    private AdminRankingsSnapshotsRankedResponse instagramStatus() {
        return status("instagram");
    }

    private AdminRankingsSnapshotsRankedResponse status(String platform) {
        return thumbnailService.getRefreshStatuses().stream()
                .filter(status -> platform.equals(status.platform()))
                .findFirst()
                .orElseThrow();
    }

    /** thumbnail 칼럼이 filename이고, thumbs에 그 이름으로 imageUrl에서 받은 이미지가 저장돼 있다 */
    private void assertStored(TrendRankingLink link, String filename, String imageUrl) throws IOException {
        assertThat(thumbnailOf(link)).isEqualTo(filename);
        assertThat(Files.readAllBytes(uploadRoot.resolve("images/thumbs").resolve(filename)))
                .isEqualTo(image(imageUrl).fetched().body());
    }

    private TrendRankingLink link(Long rankingId, String url, String thumbnail, int sortOrder) {
        return linkRepository.save(TrendRankingLink.create(rankingId, "제목", url, thumbnail, null, null, sortOrder));
    }

    private void changeThumbnail(TrendRankingLink link, String thumbnail) {
        TrendRankingLink saved = linkRepository.findById(link.getId()).orElseThrow();
        saved.changeThumbnail(thumbnail);
        linkRepository.save(saved);
    }

    private String thumbnailOf(TrendRankingLink link) {
        return linkRepository.findById(link.getId()).orElseThrow().getThumbnail();
    }

    /** JPEG 앞부분(FF D8 FF) 뒤에 주소를 붙인 가짜 이미지. 주소마다 내용이 달라 어느 이미지를 저장했는지 알 수 있다 */
    private static Response image(String url) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(0xFF);
        body.write(0xD8);
        body.write(0xFF);
        body.writeBytes(url.getBytes(StandardCharsets.UTF_8));
        return new Response(200, new Fetched(URI.create(url), "image/jpeg", body.toByteArray()));
    }

    /** PNG 앞부분(8바이트) 뒤에 글자를 붙인 가짜 이미지 */
    private static byte[] png() {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.writeBytes(new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
        body.writeBytes("uploaded".getBytes(StandardCharsets.UTF_8));
        return body.toByteArray();
    }

    private static void assertErrorCode(ThrowingCallable call, RankingErrorCode errorCode) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class, e ->
                assertThat(e.getErrorCode()).isEqualTo(errorCode));
    }
}
