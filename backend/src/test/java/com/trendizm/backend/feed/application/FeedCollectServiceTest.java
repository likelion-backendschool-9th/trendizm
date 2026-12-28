package com.trendizm.backend.feed.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.trendizm.backend.feed.application.dto.AdminFeedsResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsStatusResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsStatusResponse.ErrorReason;
import com.trendizm.backend.feed.application.dto.AdminFeedsStatusResponse.FailedRow;
import com.trendizm.backend.feed.application.dto.AdminFeedsStatusResponse.LogLine;
import com.trendizm.backend.feed.application.dto.AdminFeedsStatusResponse.PlatformCount;
import com.trendizm.backend.feed.application.dto.AdminFeedsStatusResponse.StageTime;
import com.trendizm.backend.feed.application.dto.AdminFeedsThumbnailsCleanupResponse;
import com.trendizm.backend.feed.application.exception.FeedErrorCode;
import com.trendizm.backend.feed.application.port.FeedCollectService;
import com.trendizm.backend.feed.application.port.out.ClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedRepository;
import com.trendizm.backend.feed.application.port.out.external.FeedCollectPusher;
import com.trendizm.backend.feed.application.port.out.external.FeedPipeline;
import com.trendizm.backend.feed.application.port.out.external.FeedPipeline.ProgressListener;
import com.trendizm.backend.feed.application.port.out.external.FeedPipelineCluster;
import com.trendizm.backend.feed.application.port.out.external.FeedPipelineLink;
import com.trendizm.backend.feed.application.port.out.external.FeedPipelineResult;
import com.trendizm.backend.feed.application.port.out.external.FeedPipelineRow;
import com.trendizm.backend.feed.domain.entity.Cluster;
import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.entity.FeedCluster;
import com.trendizm.backend.feed.domain.enums.FeedCollectJobState;
import com.trendizm.backend.feed.domain.enums.FeedCollectStage;
import com.trendizm.backend.feed.domain.enums.FeedFormat;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.ranking.application.port.out.RankingLinkRepository;
import com.trendizm.backend.ranking.domain.entity.TrendRankingLink;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;

/**
 * 피드 수집 파이프라인(FeedPipeline: Python·Instagram·TikTok 호출 코드·Gemini)은 목으로 바꾼다. 파이프라인 실행은 PythonFeedPipelineTest에서 따로 검사한다.
 * 순위 링크는 실제 RankingService(getAllLinks)로 읽는다. 업로드 이미지 폴더는 임시 폴더로 바꾼다.
 * 수집은 서비스의 작업 스레드에서 돌므로 @Transactional을 붙이지 않고(테스트 트랜잭션의 데이터는 다른 스레드에서 보이지 않는다)
 * 작업이 끝나기를 기다린 뒤 검사하고, 테스트가 끝나면 테이블을 비운다.
 */
@SpringBootTest
@Sql(statements = {"DELETE FROM feed_clusters", "DELETE FROM clusters", "DELETE FROM feeds",
        "DELETE FROM trend_ranking_links"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
@DisplayName("피드 수집")
class FeedCollectServiceTest {

    @TempDir
    static Path uploadRoot;

    @DynamicPropertySource
    static void uploadDirectory(DynamicPropertyRegistry registry) {
        registry.add("trendizm.upload.image.dir", () -> uploadRoot.resolve("images").toString());
    }

    private static final String FOLDER = "feeds_20261206_153000";
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1, 2, 3};
    private static final LocalDateTime PUBLISHED_AT = LocalDateTime.of(2026, 12, 1, 10, 0);

    @Autowired
    private FeedCollectService collectService;

    @Autowired
    private RankingLinkRepository linkRepository;

    @Autowired
    private FeedRepository feedRepository;

    @Autowired
    private ClusterRepository clusterRepository;

    @Autowired
    private FeedClusterRepository feedClusterRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private FeedPipeline pipeline;

    @MockitoSpyBean
    private FeedCollectPusher pusher;

    @Test
    @DisplayName("Gemini에 넘기는 클러스터 이름은 기존 클러스터 전체이고 최근에 만든 것부터다")
    void 클러스터_이름_순서() {
        clusterRepository.save(Cluster.create("맛집"));
        clusterRepository.save(Cluster.create("브이로그"));
        clusterRepository.save(Cluster.create("게임"));
        link("영상", "https://www.youtube.com/shorts/f1-BaZrAS64");
        AtomicReference<List<String>> sentClusters = new AtomicReference<>();
        given(pipeline.collect(anyList(), anyList(), any())).willAnswer(invocation -> {
            sentClusters.set(invocation.getArgument(1));
            return new FeedPipelineResult(FOLDER, List.of(), 0);
        });

        runAndWait();

        assertThat(sentClusters.get()).containsExactly("게임", "브이로그", "맛집");
    }

    @Test
    @DisplayName("순위 링크에서 영상만 골라(같은 영상은 최근 링크 하나로, 이미 있는 피드는 빼고) 넘기고, feed.csv를 피드·클러스터로 저장한다")
    void 수집과_저장() {
        feedRepository.save(Feed.create(FeedPlatform.instagram, "OLD1", FeedFormat.SHORT, "예전 피드", null, null,
                "https://www.instagram.com/p/OLD1/", null, null, null));
        Cluster existing = clusterRepository.save(Cluster.create("맛집"));
        // getAllLinks는 최근에 저장한 링크부터 준다
        link("가로 영상(예전 링크)", "https://www.youtube.com/watch?v=IVdyt2pNxn8");
        link("이미 모은 영상", "https://www.instagram.com/p/OLD1/");
        link("스레드", "https://www.threads.com/@a/post/B1");
        link("릴스", "https://www.instagram.com/haniljubang/reel/DgglpMLzLCk/");
        link("가로 영상(최근 링크)", "https://youtu.be/IVdyt2pNxn8");

        AtomicReference<List<FeedPipelineLink>> sentLinks = new AtomicReference<>();
        AtomicReference<List<String>> sentClusters = new AtomicReference<>();
        AtomicInteger analyzedDuringRun = new AtomicInteger(-1);
        given(pipeline.collect(anyList(), anyList(), any())).willAnswer(invocation -> {
            sentLinks.set(invocation.getArgument(0));
            sentClusters.set(invocation.getArgument(1));
            invocation.<ProgressListener>getArgument(2).onProgress(1, 2);
            analyzedDuringRun.set(collectService.getCollectStatus().analyzedCount());
            return new FeedPipelineResult(FOLDER, List.of(
                    row(2, "youtube", "IVdyt2pNxn8", "LONG", "youtube_IVdyt2pNxn8.jpg", "https://youtu.be/IVdyt2pNxn8",
                            "120", List.of(cluster(" 맛집 ", 60), cluster("#우주 탐사", 80), cluster("맛집", 90),
                                    cluster("가".repeat(51), 100)), "1000", "2026-12-01T10:00:00"),
                    row(3, "instagram", "DgglpMLzLCk", "SHORT", "instagram_DgglpMLzLCk.jpg",
                            "https://www.instagram.com/haniljubang/reel/DgglpMLzLCk/", "34", List.of(cluster("방어회", 95)),
                            "", "")),
                    1);
        });
        given(pipeline.readThumbnail(FOLDER, "youtube_IVdyt2pNxn8.jpg")).willReturn(Optional.of(JPEG));
        given(pipeline.readThumbnail(FOLDER, "instagram_DgglpMLzLCk.jpg"))
                .willReturn(Optional.of("<html>".getBytes(StandardCharsets.UTF_8)));

        AdminFeedsStatusResponse result = runAndWait();

        assertThat(sentLinks.get()).extracting(FeedPipelineLink::platform, FeedPipelineLink::externalId,
                        FeedPipelineLink::url, FeedPipelineLink::title)
                .containsExactly(
                        tuple(FeedPlatform.youtube, "IVdyt2pNxn8",
                                "https://youtu.be/IVdyt2pNxn8", "가로 영상(최근 링크)"),
                        tuple(FeedPlatform.instagram, "DgglpMLzLCk",
                                "https://www.instagram.com/haniljubang/reel/DgglpMLzLCk/", "릴스"));
        assertThat(sentLinks.get().getFirst().publishedAt()).isEqualTo(PUBLISHED_AT);
        assertThat(sentClusters.get()).containsExactly("맛집");
        assertThat(analyzedDuringRun.get()).isEqualTo(1);

        assertThat(result.state()).isEqualTo(FeedCollectJobState.COMPLETED);
        assertThat(result.finishedAt()).isNotNull();
        assertThat(result.linkCount()).isEqualTo(5);
        assertThat(result.unsupportedCount()).isEqualTo(1);
        assertThat(result.alreadyCollectedCount()).isEqualTo(1);
        assertThat(result.targetCount()).isEqualTo(2);
        assertThat(result.analyzedCount()).isEqualTo(2);
        assertThat(result.pipelineErrorCount()).isEqualTo(1);
        assertThat(result.folder()).isEqualTo(FOLDER);
        assertThat(result.rowCount()).isEqualTo(2);
        assertThat(result.createdCount()).isEqualTo(2);
        assertThat(result.skippedCount()).isZero();
        assertThat(result.failedCount()).isZero();
        assertThat(result.clusterCreatedCount()).isEqualTo(2);
        assertThat(result.thumbnailMissingCount()).isEqualTo(1);
        assertThat(result.message()).contains("피드 2건을 저장했습니다", FOLDER + "/errors.json");

        Feed youtube = feed(FeedPlatform.youtube, "IVdyt2pNxn8");
        assertThat(youtube.getFormat()).isEqualTo(FeedFormat.LONG);
        assertThat(youtube.getTitle()).isEqualTo("제목 youtube");
        assertThat(youtube.getProfileName()).isEqualTo("채널");
        assertThat(youtube.getSourceUrl()).isEqualTo("https://youtu.be/IVdyt2pNxn8");
        assertThat(youtube.getDurationSeconds()).isEqualTo(120);
        assertThat(youtube.getViewCount()).isEqualTo(1000L);
        assertThat(youtube.getPublishedAt()).isEqualTo(PUBLISHED_AT);
        assertThat(youtube.getThumbnail()).isEqualTo("20261206-153000-feeds-youtube-IVdyt2pNxn8.jpg");
        assertThat(uploadRoot.resolve("images/feeds/20261206-153000-feeds-youtube-IVdyt2pNxn8.jpg"))
                .exists().hasBinaryContent(JPEG);

        Feed instagram = feed(FeedPlatform.instagram, "DgglpMLzLCk");
        assertThat(instagram.getThumbnail()).isNull();
        assertThat(instagram.getViewCount()).isNull();
        assertThat(instagram.getPublishedAt()).isNull();

        Cluster space = clusterRepository.findByName("#우주 탐사").orElseThrow();
        Cluster fish = clusterRepository.findByName("방어회").orElseThrow();
        assertThat(space.isPublic()).isFalse();
        assertThat(clusterRepository.findAllByOrderByIdDesc()).hasSize(3);
        // 같은 이름(다듬은 뒤)은 연관도가 높은 쪽 하나, 쓸 수 없는 이름(50자 초과)은 뺀다. 연관도 높은 순으로 저장한다
        assertThat(feedClusterRepository.findByFeedIdOrderByIdAsc(youtube.getId()))
                .extracting(FeedCluster::getClusterId, FeedCluster::getRelevance)
                .containsExactly(tuple(existing.getId(), 90), tuple(space.getId(), 80));
        assertThat(feedClusterRepository.findByFeedIdOrderByIdAsc(instagram.getId()))
                .extracting(FeedCluster::getClusterId, FeedCluster::getRelevance)
                .containsExactly(tuple(fish.getId(), 95));
    }

    @Test
    @DisplayName("값이 틀린 줄은 failed에 줄 번호와 이유를 남기고, 나머지 줄은 저장한다")
    void 틀린_줄() {
        link("영상", "https://www.youtube.com/shorts/f1-BaZrAS64");
        given(pipeline.collect(anyList(), anyList(), any())).willReturn(new FeedPipelineResult(FOLDER, List.of(
                new FeedPipelineRow(2, "", "", "", "", "", "", "", "", null, "", "", "열이 2개입니다. 헤더는 11개입니다."),
                row(3, "youtube", "notTarget01", "SHORT", "", "https://youtu.be/notTarget01", "", List.of(), "", ""),
                row(4, "youtube", "f1-BaZrAS64", "MID", "", "https://youtu.be/f1-BaZrAS64", "", List.of(), "", ""),
                row(5, "youtube", "f1-BaZrAS64", "SHORT", "", "https://youtu.be/f1-BaZrAS64", "1분", List.of(), "", ""),
                row(6, "youtube", "f1-BaZrAS64", "SHORT", "", "https://youtu.be/f1-BaZrAS64", "", null, "", ""),
                row(7, "youtube", "f1-BaZrAS64", "SHORT", "", "https://youtu.be/f1-BaZrAS64", "", List.of(), "",
                        "어제"),
                row(8, "youtube", "f1-BaZrAS64", "SHORT", "", "https://youtu.be/f1-BaZrAS64", "",
                        List.of(cluster("쇼츠", 0)), "", ""),
                row(9, "youtube", "f1-BaZrAS64", "SHORT", "", "https://youtu.be/f1-BaZrAS64", "59",
                        List.of(cluster("쇼츠", 50)), "", "")), 0));

        AdminFeedsStatusResponse result = runAndWait();

        assertThat(result.state()).isEqualTo(FeedCollectJobState.COMPLETED);
        assertThat(result.createdCount()).isEqualTo(1);
        assertThat(result.failedCount()).isEqualTo(7);
        assertThat(result.failed()).extracting(FailedRow::line).containsExactly(2, 3, 4, 5, 6, 7, 8);
        assertThat(result.failed()).extracting(FailedRow::reason).satisfiesExactly(
                reason -> assertThat(reason).contains("열이 2개"),
                reason -> assertThat(reason).contains("넘긴 영상이 아닙니다"),
                reason -> assertThat(reason).contains("format"),
                reason -> assertThat(reason).contains("duration_seconds"),
                reason -> assertThat(reason).contains("clusters"),
                reason -> assertThat(reason).contains("published_at"),
                reason -> assertThat(reason).contains("연관도"));
        assertThat(result.message()).contains("저장하지 못한 줄 7건");
        assertThat(feed(FeedPlatform.youtube, "f1-BaZrAS64").getDurationSeconds()).isEqualTo(59);
    }

    @Test
    @DisplayName("요소가 10개를 넘으면 연관도가 높은 10개만 저장한다")
    void 연관도_높은_10개() {
        link("영상", "https://www.youtube.com/shorts/f1-BaZrAS64");
        List<FeedPipelineCluster> clusters = IntStream.rangeClosed(1, 12)
                .mapToObj(i -> cluster("요소" + i, i * 5))
                .toList();
        given(pipeline.collect(anyList(), anyList(), any())).willReturn(new FeedPipelineResult(FOLDER, List.of(
                row(2, "youtube", "f1-BaZrAS64", "SHORT", "", "https://youtu.be/f1-BaZrAS64", "", clusters, "", "")),
                0));

        AdminFeedsStatusResponse result = runAndWait();

        assertThat(result.createdCount()).isEqualTo(1);
        assertThat(result.clusterCreatedCount()).isEqualTo(10);
        Long feedId = feed(FeedPlatform.youtube, "f1-BaZrAS64").getId();
        assertThat(feedClusterRepository.findByFeedIdOrderByIdAsc(feedId)).extracting(FeedCluster::getRelevance)
                .containsExactly(60, 55, 50, 45, 40, 35, 30, 25, 20, 15);
        assertThat(clusterRepository.findByName("요소1")).isEmpty();
        assertThat(clusterRepository.findByName("요소2")).isEmpty();
    }

    @Test
    @DisplayName("파이프라인이 도는 사이 같은 영상이 저장됐으면 건너뛴다")
    void 그_사이_저장된_영상() {
        link("영상", "https://www.youtube.com/shorts/f1-BaZrAS64");
        given(pipeline.collect(anyList(), anyList(), any())).willAnswer(invocation -> {
            feedRepository.save(Feed.create(FeedPlatform.youtube, "f1-BaZrAS64", FeedFormat.SHORT, "먼저 저장", null,
                    null, "https://www.youtube.com/shorts/f1-BaZrAS64", null, null, null));
            return new FeedPipelineResult(FOLDER, List.of(row(2, "youtube", "f1-BaZrAS64", "SHORT", "",
                    "https://www.youtube.com/shorts/f1-BaZrAS64", "", List.of(cluster("쇼츠", 50)), "", "")), 0);
        });

        AdminFeedsStatusResponse result = runAndWait();

        assertThat(result.skippedCount()).isEqualTo(1);
        assertThat(result.createdCount()).isZero();
        assertThat(feed(FeedPlatform.youtube, "f1-BaZrAS64").getTitle()).isEqualTo("먼저 저장");
        assertThat(clusterRepository.findByName("쇼츠")).isEmpty();
    }

    @Test
    @DisplayName("새로 모을 영상이 없으면 파이프라인을 실행하지 않고 끝낸다")
    void 대상이_없으면_실행하지_않음() {
        feedRepository.save(Feed.create(FeedPlatform.instagram, "OLD1", FeedFormat.SHORT, "예전 피드", null, null,
                "https://www.instagram.com/p/OLD1/", null, null, null));
        link("이미 모은 영상", "https://www.instagram.com/p/OLD1/");
        link("스레드", "https://www.threads.com/@a/post/B1");

        AdminFeedsStatusResponse result = runAndWait();

        assertThat(result.state()).isEqualTo(FeedCollectJobState.COMPLETED);
        assertThat(result.message()).isEqualTo("새로 수집할 영상이 없습니다.");
        verify(pipeline, never()).collect(anyList(), anyList(), any());
    }

    @Test
    @DisplayName("파이프라인이 실패하면 FAILED이고 message에 이유가 보인다")
    void 파이프라인_실패() {
        link("영상", "https://www.youtube.com/shorts/f1-BaZrAS64");
        given(pipeline.collect(anyList(), anyList(), any()))
                .willThrow(new IllegalStateException("피드 수집 파이프라인이 실패했습니다(종료 코드 1)"));

        AdminFeedsStatusResponse result = runAndWait();

        assertThat(result.state()).isEqualTo(FeedCollectJobState.FAILED);
        assertThat(result.message()).contains("종료 코드 1");
        verify(pipeline, never()).readThumbnail(anyString(), eq("youtube_f1-BaZrAS64.jpg"));
    }

    @Test
    @DisplayName("단계와 시각, 플랫폼별 대상 수, 이유별 실패 수를 상태에 담고, 파이프라인 로그는 그때의 단계를 붙여 원문 그대로 화면에 보낸다")
    void 단계와_로그() {
        link("쇼츠", "https://www.youtube.com/shorts/f1-BaZrAS64");
        link("릴스 1", "https://www.instagram.com/p/AAA1/");
        link("릴스 2", "https://www.instagram.com/p/AAA2/");
        link("릴스 3", "https://www.instagram.com/p/AAA3/");
        AtomicReference<AdminFeedsStatusResponse> collecting = new AtomicReference<>();
        AtomicReference<AdminFeedsStatusResponse> analyzing = new AtomicReference<>();
        given(pipeline.collect(anyList(), anyList(), any())).willAnswer(invocation -> {
            ProgressListener listener = invocation.getArgument(2);
            collecting.set(collectService.getCollectStatus());
            listener.onLog("피드 수집 시작");
            listener.onError("영상 게시물이 아닙니다(type Image)");
            listener.onProgress(1, 4);
            listener.onReady(3, 4);
            listener.onLog("[완료] youtube f1-BaZrAS64 SHORT 34초: 맛집");
            listener.onProgress(2, 4);
            listener.onError("HTTP 403");
            listener.onProgress(3, 4);
            listener.onError("HTTP 403");
            listener.onProgress(4, 4);
            analyzing.set(collectService.getCollectStatus());
            return new FeedPipelineResult(FOLDER, List.of(row(2, "youtube", "f1-BaZrAS64", "SHORT", "",
                    "https://www.youtube.com/shorts/f1-BaZrAS64", "34", List.of(cluster("맛집", 90)), "", "")), 3);
        });

        AdminFeedsStatusResponse result = runAndWait();

        assertThat(collecting.get().stages()).extracting(StageTime::stage)
                .containsExactly(FeedCollectStage.SELECT, FeedCollectStage.METADATA);
        assertThat(collecting.get().stages().getFirst().finishedAt()).isNotNull();
        assertThat(collecting.get().stages().getLast().finishedAt()).isNull();
        assertThat(collecting.get().targetPlatforms()).containsExactly(
                new PlatformCount(FeedPlatform.youtube, 1), new PlatformCount(FeedPlatform.instagram, 3));
        assertThat(collecting.get().readyCount()).isZero();

        assertThat(analyzing.get().stages()).extracting(StageTime::stage).containsExactly(
                FeedCollectStage.SELECT, FeedCollectStage.METADATA, FeedCollectStage.ANALYZE);
        assertThat(analyzing.get().readyCount()).isEqualTo(3);
        assertThat(analyzing.get().analyzedCount()).isEqualTo(4);
        assertThat(analyzing.get().pipelineErrorCount()).isEqualTo(3);
        assertThat(analyzing.get().pipelineErrorReasons()).containsExactly(
                new ErrorReason(FeedCollectStage.ANALYZE, "HTTP 403", 2),
                new ErrorReason(FeedCollectStage.METADATA, "영상 게시물이 아닙니다(type Image)", 1));

        assertThat(result.stages()).extracting(StageTime::stage).containsExactly(FeedCollectStage.values());
        assertThat(result.stages()).allSatisfy(stage -> assertThat(stage.finishedAt()).isNotNull());
        assertThat(result.stages().getLast().finishedAt()).isEqualTo(result.finishedAt());
        assertThat(result.pipelineErrorCount()).isEqualTo(3);

        ArgumentCaptor<LogLine> lines = ArgumentCaptor.forClass(LogLine.class);
        verify(pusher, times(2)).pushLog(lines.capture());
        assertThat(lines.getAllValues()).extracting(LogLine::stage, LogLine::text).containsExactly(
                tuple(FeedCollectStage.METADATA, "피드 수집 시작"),
                tuple(FeedCollectStage.ANALYZE, "[완료] youtube f1-BaZrAS64 SHORT 34초: 맛집"));

        // 이전 수집을 비운 뒤 상태를 보내고, 마지막으로 보낸 상태가 조회한 상태와 같다
        InOrder order = inOrder(pusher);
        order.verify(pusher).start();
        ArgumentCaptor<AdminFeedsStatusResponse> statuses = ArgumentCaptor.forClass(AdminFeedsStatusResponse.class);
        order.verify(pusher, atLeastOnce()).pushStatus(statuses.capture());
        assertThat(statuses.getAllValues().getLast()).isEqualTo(result);
    }

    @Test
    @DisplayName("파이프라인이 실패하면 FAILED이고 단계는 멈춘 곳에서 끝난다. 끝난 뒤에 온 로그와 진행 알림은 버린다")
    void 실패한_단계() {
        link("쇼츠", "https://www.youtube.com/shorts/f1-BaZrAS64");
        AtomicReference<ProgressListener> listener = new AtomicReference<>();
        given(pipeline.collect(anyList(), anyList(), any())).willAnswer(invocation -> {
            listener.set(invocation.getArgument(2));
            throw new IllegalStateException("종료 코드 1");
        });

        AdminFeedsStatusResponse result = runAndWait();
        listener.get().onLog("늦은 로그");
        listener.get().onReady(1, 1);
        listener.get().onProgress(1, 1);

        assertThat(result.state()).isEqualTo(FeedCollectJobState.FAILED);
        assertThat(result.message()).contains("종료 코드 1");
        assertThat(result.stages()).extracting(StageTime::stage)
                .containsExactly(FeedCollectStage.SELECT, FeedCollectStage.METADATA);
        assertThat(result.stages().getLast().finishedAt()).isEqualTo(result.finishedAt());
        assertThat(collectService.getCollectStatus()).isEqualTo(result);
        verify(pusher, never()).pushLog(any());
    }

    @Test
    @DisplayName("진행 중에 다시 시작하면 409 FEED_COLLECT_RUNNING. 파이프라인 실행 중에는 message에 단계가 보인다")
    void 진행_중에는_다시_시작하지_않음() throws InterruptedException {
        link("영상", "https://www.youtube.com/shorts/f1-BaZrAS64");
        CountDownLatch pipelineStarted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        given(pipeline.collect(anyList(), anyList(), any())).willAnswer(invocation -> {
            pipelineStarted.countDown();
            release.await(5, TimeUnit.SECONDS);
            return new FeedPipelineResult(FOLDER, List.of(), 1);
        });
        try {
            AdminFeedsResponse.Collect started = collectService.startCollect();
            assertThat(started.state()).isEqualTo(FeedCollectJobState.RUNNING);
            assertThat(started.startedAt()).isNotNull();

            assertThat(pipelineStarted.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(collectService.getCollectStatus().message())
                    .isEqualTo("파이프라인이 영상 1건의 정보를 모으고 분석하는 중입니다.");
            assertThatThrownBy(() -> collectService.startCollect())
                    .isInstanceOfSatisfying(BusinessException.class, e ->
                            assertThat(e.getErrorCode()).isEqualTo(FeedErrorCode.FEED_COLLECT_RUNNING));
            // 수집 중에는 썸네일 정리(찾기·지우기)도 하지 않는다
            assertThatThrownBy(() -> collectService.findOrphanThumbnails())
                    .isInstanceOfSatisfying(BusinessException.class, e ->
                            assertThat(e.getErrorCode()).isEqualTo(FeedErrorCode.FEED_COLLECT_RUNNING));
            assertThatThrownBy(() -> collectService.cleanupThumbnails())
                    .isInstanceOfSatisfying(BusinessException.class, e ->
                            assertThat(e.getErrorCode()).isEqualTo(FeedErrorCode.FEED_COLLECT_RUNNING));
        } finally {
            release.countDown();
        }
        assertThat(awaitFinished().state()).isEqualTo(FeedCollectJobState.COMPLETED);
    }

    @Test
    @DisplayName("썸네일 정리: 피드 썸네일 폴더에서 feeds.thumbnail(숨긴 피드 포함)에 없는 파일만 찾고(GET), 지운다(POST). 다른 폴더·하위 폴더·숨김 파일은 그대로다")
    void 썸네일_정리() throws IOException {
        Path feeds = uploadRoot.resolve("images/feeds");
        Path thumbs = uploadRoot.resolve("images/thumbs");
        // 다른 테스트가 남긴 파일을 지우고 시작한다
        try (Stream<Path> files = Files.list(feeds)) {
            for (Path file : files.toList()) {
                if (Files.isRegularFile(file)) {
                    Files.delete(file);
                }
            }
        }
        Files.createDirectories(feeds.resolve("sub"));
        Files.createDirectories(thumbs);
        for (Path file : List.of(feeds.resolve("used.jpg"), feeds.resolve("hidden-used.jpg"),
                feeds.resolve("orphan-a.jpg"), feeds.resolve("orphan-b.webp"), feeds.resolve(".keep"),
                feeds.resolve("sub/inner.jpg"), thumbs.resolve("meme.jpg"))) {
            Files.write(file, JPEG);
        }
        feedWithThumbnail("USED", "used.jpg");
        Long hidden = feedWithThumbnail("HIDDEN", "hidden-used.jpg");
        jdbcTemplate.update("UPDATE feeds SET status = 'HIDDEN' WHERE id = ?", hidden);
        feedWithThumbnail("NONE", null);

        AdminFeedsThumbnailsCleanupResponse preview = collectService.findOrphanThumbnails();

        assertThat(preview.fileCount()).isEqualTo(4);
        assertThat(preview.orphanCount()).isEqualTo(2);
        assertThat(preview.files()).containsExactly("orphan-a.jpg", "orphan-b.webp");
        assertThat(feeds.resolve("orphan-a.jpg")).exists();

        AdminFeedsThumbnailsCleanupResponse.Cleanup cleaned = collectService.cleanupThumbnails();

        assertThat(cleaned.fileCount()).isEqualTo(4);
        assertThat(cleaned.deletedCount()).isEqualTo(2);
        assertThat(cleaned.deleted()).containsExactly("orphan-a.jpg", "orphan-b.webp");
        assertThat(cleaned.failed()).isEmpty();
        assertThat(feeds.resolve("orphan-a.jpg")).doesNotExist();
        assertThat(feeds.resolve("orphan-b.webp")).doesNotExist();
        for (Path kept : List.of(feeds.resolve("used.jpg"), feeds.resolve("hidden-used.jpg"), feeds.resolve(".keep"),
                feeds.resolve("sub/inner.jpg"), thumbs.resolve("meme.jpg"))) {
            assertThat(kept).exists();
        }
        assertThat(collectService.cleanupThumbnails().deletedCount()).isZero();
    }

    private Long feedWithThumbnail(String externalId, String thumbnail) {
        return feedRepository.save(Feed.create(FeedPlatform.youtube, externalId, FeedFormat.SHORT, "썸네일 " + externalId,
                null, thumbnail, "https://www.youtube.com/shorts/" + externalId, null, null, null)).getId();
    }

    private void link(String title, String url) {
        linkRepository.save(TrendRankingLink.create(1L, title, url, null, "설명", PUBLISHED_AT, 0));
    }

    private Feed feed(FeedPlatform platform, String externalId) {
        return feedRepository.findByPlatformAndExternalIdIn(platform, List.of(externalId)).getFirst();
    }

    /** title은 "제목 {platform}", profile_name은 "채널"인 줄 */
    private static FeedPipelineRow row(int line, String platform, String externalId, String format, String thumbnail,
                                       String sourceUrl, String duration, List<FeedPipelineCluster> clusters,
                                       String viewCount,
                                       String publishedAt) {
        return new FeedPipelineRow(line, platform, externalId, format, "제목 " + platform, "채널", thumbnail, sourceUrl,
                duration, clusters, viewCount, publishedAt, null);
    }

    private static FeedPipelineCluster cluster(String name, int relevance) {
        return new FeedPipelineCluster(name, relevance);
    }

    private AdminFeedsStatusResponse runAndWait() {
        collectService.startCollect();
        return awaitFinished();
    }

    private AdminFeedsStatusResponse awaitFinished() {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        AdminFeedsStatusResponse status = collectService.getCollectStatus();
        while (status.state().isActive()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("피드 수집이 10초 안에 끝나지 않았습니다: " + status);
            }
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
            status = collectService.getCollectStatus();
        }
        return status;
    }
}
