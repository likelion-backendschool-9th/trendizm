package com.trendizm.backend.feed.application.port.in;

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
import com.trendizm.backend.feed.application.port.in.lib.FeedSourceUrl;
import com.trendizm.backend.feed.application.port.in.lib.FeedSourceUrl.FeedSource;
import com.trendizm.backend.feed.application.port.in.lib.FeedThumbnailFilename;
import com.trendizm.backend.feed.application.port.out.ClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedRepository;
import com.trendizm.backend.feed.application.port.out.external.FeedCollectPusher;
import com.trendizm.backend.feed.application.port.out.external.FeedPipeline;
import com.trendizm.backend.feed.application.port.out.external.FeedPipelineCluster;
import com.trendizm.backend.feed.application.port.out.external.FeedPipelineLink;
import com.trendizm.backend.feed.application.port.out.external.FeedPipelineResult;
import com.trendizm.backend.feed.application.port.out.external.FeedPipelineRow;
import com.trendizm.backend.feed.application.port.out.external.FeedThumbnailStorage;
import com.trendizm.backend.feed.domain.entity.Cluster;
import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.entity.FeedCluster;
import com.trendizm.backend.feed.domain.enums.FeedCollectJobState;
import com.trendizm.backend.feed.domain.enums.FeedCollectStage;
import com.trendizm.backend.feed.domain.enums.FeedFormat;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.web.ImageType;
import com.trendizm.backend.ranking.application.dto.RankingLinkSourceResponse;
import com.trendizm.backend.ranking.application.port.RankingService;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 트렌드 피드 수집. 순위 링크의 영상을 피드 수집 파이프라인(FeedPipeline, python/feed/feed_pipeline.py)으로 분석해
 * feeds·clusters·feed_clusters에 저장한다.
 * 1. 대상 고르기: 순위 링크 전부(RankingService.getAllLinks, 최근 링크부터)의 주소에서 플랫폼과 영상 ID를 꺼낸다(FeedSourceUrl).
 *    영상 게시물 주소가 아니면 빼고, 같은 영상은 하나로 묶고(처음 나온 링크의 값을 쓴다), 이미 피드에 있는 영상은 뺀다.
 * 2. 파이프라인 실행: 대상과 기존 클러스터 이름(최근에 만든 것부터)을 넘긴다. 파이프라인이 영상 정보를 모으고 Gemini로 영상을
 *    분석해 결과 폴더(python/cache/feeds_YYYYMMDD_HHmmSS)에 feed.csv와 썸네일을 남긴다. 몇 시간 걸릴 수 있다.
 *    파이프라인은 앞에서부터 정해진 수(feed_pipeline.py MAX_PROMPT_CLUSTERS)만 Gemini에 넘긴다.
 * 3. 저장: feed.csv를 한 줄씩 차례로 저장한다. 줄마다 짧은 트랜잭션이라, 한 줄이 실패해도 다른 줄은 저장된다.
 *    - 값이 틀린 줄은 failed에 이유와 함께 남긴다. 그 사이 같은 영상이 저장돼 있으면 건너뛴다(skipped).
 *    - 썸네일은 결과 폴더의 파일을 형식(확장자와 파일 앞부분) 확인 뒤 업로드 이미지 폴더의 feeds로 복사하고(FeedThumbnailFilename),
 *      그 파일명을 thumbnail에 넣는다(주소 /images/feeds/{파일명}은 FeedResponse가 만든다). 없거나 이미지가 아니면 썸네일 없이 저장한다.
 *      복사한 뒤 피드 저장이 실패하면 파일만 남는다. 이런 파일은 썸네일 정리(cleanupThumbnails)로 지운다.
 *    - 클러스터는 이름을 다듬고(Cluster.normalizeName: 제어 문자와 앞뒤 공백만 지운다) 글자 그대로 같은 이름이 있으면 그 클러스터를,
 *      없으면 새로 만들어(비공개) feed_clusters로 잇는다. 연관도(1~100)도 함께 저장한다. 같은 이름이 두 번 있으면 높은 연관도 하나만
 *      두고, 연관도 높은 순으로 FeedCluster.MAX_PER_FEED개까지만 잇는다(파이프라인도 같게 맞춰 내지만 한 번 더 지킨다).
 * 작업 스레드와 상태는 순위 썸네일 갱신(ranking RankingThumbnailServiceImpl)과 같은 방식이다.
 * - 작업은 서버에 하나만 돈다. 실행 중에 다시 시작하면 409다.
 * - 썸네일 정리(찾기·지우기)는 수집과 같이 돌지 않는다. 시작(startCollect)과 정리가 같은 잠금(synchronized)을 쓰고,
 *   수집이 돌고 있으면 정리는 409다. 수집은 썸네일을 복사한 뒤 피드를 저장해서, 같이 돌면 저장 직전의 파일을 지울 수 있다.
 * - 상태가 바뀌거나 파이프라인이 로그를 내면 연결된 관리자 화면에 보낸다(FeedCollectPusher).
 * - 상태는 메모리에만 둔다. 서버를 다시 켜면 IDLE로 돌아가고, 진행 중이던 작업은 멈춘다. 파이프라인은 SIGTERM을 받으면
 *   Instagram·TikTok 호출 코드가 시작한 실행을 중단한다. Gemini 분석 결과는 파이프라인이 따로 보관해(python/cache/feed_analysis_cache.jsonl)
 *   다시 실행하면 그 영상은 다시 분석하지 않는다.
 * - 작업 스레드는 프록시를 거치지 않고 run()을 부르므로 클래스의 readOnly 트랜잭션이 걸리지 않는다. 파이프라인 실행 중에는
 *   DB 연결을 잡지 않고, 조회는 저장소 메서드의 트랜잭션으로, 저장은 줄마다 transactionTemplate으로 한다.
 */
@Slf4j
@Service
@Transactional(readOnly = true)
public class FeedCollectServiceImpl implements FeedCollectService {

    /**
     * 서버를 끌 때 작업 스레드가 멈추기를 기다리는 최대 시간. 파이프라인 실행 중이면 Python이 SIGTERM을 받고
     * Instagram·TikTok 호출 코드의 실행을 중단할 시간(PythonFeedPipeline.TERMINATE_GRACE)을 준다
     */
    static final Duration SHUTDOWN_WAIT = Duration.ofSeconds(8);

    /** 이미 있는 피드를 찾을 때 한 번에 넘기는 영상 ID 수(IN 조건 길이) */
    static final int EXISTING_LOOKUP_CHUNK = 500;

    /** 상태의 failed 목록에 담는 최대 줄 수. 수는 failedCount가 모두 센다 */
    static final int MAX_FAILED_SHOWN = 100;

    /** 상태의 pipelineErrorReasons에 담는 최대 이유 수. 전체 수는 pipelineErrorCount가 센다 */
    static final int MAX_ERROR_REASONS_SHOWN = 50;

    private static final Pattern EXTERNAL_ID = Pattern.compile("^[A-Za-z0-9_-]{1," + Feed.EXTERNAL_ID_MAX_LENGTH + "}$");

    private final RankingService rankingService;
    private final FeedRepository feedRepository;
    private final ClusterRepository clusterRepository;
    private final FeedClusterRepository feedClusterRepository;
    private final FeedPipeline pipeline;
    private final FeedThumbnailStorage thumbnailStorage;
    private final FeedCollectPusher pusher;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    /** 지금 상태. 작업 스레드(와 파이프라인 진행 알림)가 바뀔 때마다 새 record로 바꿔 끼우고, 조회는 읽기만 한다 */
    private volatile AdminFeedsStatusResponse status = AdminFeedsStatusResponse.idle();
    /** 마지막 작업 스레드. 서버를 끌 때 멈추게 한다. 시작·종료(synchronized)에서만 쓴다 */
    private Thread worker;

    public FeedCollectServiceImpl(RankingService rankingService, FeedRepository feedRepository,
                                  ClusterRepository clusterRepository, FeedClusterRepository feedClusterRepository,
                                  FeedPipeline pipeline, FeedThumbnailStorage thumbnailStorage,
                                  FeedCollectPusher pusher, TransactionTemplate transactionTemplate, Clock clock) {
        this.rankingService = rankingService;
        this.feedRepository = feedRepository;
        this.clusterRepository = clusterRepository;
        this.feedClusterRepository = feedClusterRepository;
        this.pipeline = pipeline;
        this.thumbnailStorage = thumbnailStorage;
        this.pusher = pusher;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    /** 플랫폼과 영상 ID. 같은 영상을 하나로 묶는다 */
    private record FeedKey(FeedPlatform platform, String externalId) {
    }

    /** 파이프라인이 영상을 처리하지 못한 단계와 이유 */
    private record ErrorKey(FeedCollectStage stage, String reason) {
    }

    /** 검사를 마친 feed.csv 한 줄. clusters는 이름을 다듬고 연관도 높은 순으로 고른 것이다 */
    private record ParsedRow(FeedPlatform platform, String externalId, FeedFormat format, String title,
                             String profileName, String sourceUrl, Integer durationSeconds, Long viewCount,
                             LocalDateTime publishedAt, List<FeedPipelineCluster> clusters) {
    }

    /**
     * 작업 스레드의 진행 상황. publish로 AdminFeedsStatusResponse를 만들어 상태(status)에 넣고 화면에 보낸다.
     * 파이프라인 진행 알림(ProgressListener)은 다른 스레드에서 오므로 publish는 synchronized이고, 끝난 상태를 넣은 뒤에는 바꾸지 않는다.
     */
    private final class Progress implements FeedPipeline.ProgressListener {
        private final Instant startedAt;
        private int linkCount;
        private int unsupportedCount;
        private int alreadyCollectedCount;
        private int targetCount;
        private List<PlatformCount> targetPlatforms = List.of();
        private int readyCount;
        private int analyzedCount;
        private int pipelineErrorCount;
        /** 처리하지 못한 이유별 수. 처음 나온 순서다 */
        private final Map<ErrorKey, Integer> pipelineErrors = new LinkedHashMap<>();
        private List<ErrorReason> pipelineErrorReasons = List.of();
        private String folder;
        private int rowCount;
        private int createdCount;
        private int skippedCount;
        private int failedCount;
        private int clusterCreatedCount;
        private int thumbnailMissingCount;
        private final List<FailedRow> failed = new ArrayList<>();
        /** 시작한 단계들. 마지막이 지금 단계다 */
        private final List<StageTime> stages = new ArrayList<>();
        /** RUNNING일 때 보여 줄 문구 */
        private String runningMessage;
        private boolean finished;

        private Progress(Instant startedAt) {
            this.startedAt = startedAt;
        }

        private synchronized void publish(FeedCollectJobState state, String message) {
            if (finished) {
                return;
            }
            finished = !state.isActive();
            Instant finishedAt = null;
            if (finished) {
                finishedAt = clock.instant();
                endStage(finishedAt);
            } else {
                runningMessage = message;
            }
            AdminFeedsStatusResponse next = new AdminFeedsStatusResponse(state, startedAt, finishedAt, linkCount,
                    unsupportedCount, alreadyCollectedCount, targetCount, targetPlatforms, readyCount, analyzedCount,
                    pipelineErrorCount, pipelineErrorReasons, folder, rowCount, createdCount, skippedCount, failedCount,
                    clusterCreatedCount, thumbnailMissingCount, message, List.copyOf(failed), List.copyOf(stages));
            // status를 끝난 상태로 바꾸면 바로 새 수집을 시작할 수 있다. 그 전에 보내야 새 수집의 화면에 섞이지 않는다
            pusher.pushStatus(next);
            status = next;
        }

        /** 다음 단계로 넘어간다. 지금 단계는 끝난 것으로 적는다 */
        private synchronized void enter(FeedCollectStage stage, String message) {
            if (finished) {
                return;
            }
            Instant now = clock.instant();
            endStage(now);
            stages.add(new StageTime(stage, now, null));
            publish(FeedCollectJobState.RUNNING, message);
        }

        private void endStage(Instant finishedAt) {
            if (!stages.isEmpty()) {
                StageTime current = stages.removeLast();
                stages.add(new StageTime(current.stage(), current.startedAt(), finishedAt));
            }
        }

        /** 아래 on… 메서드는 파이프라인의 표준 오류를 읽는 스레드에서 불린다 */
        @Override
        public synchronized void onProgress(int done, int total) {
            analyzedCount = Math.clamp(done, 0, targetCount);
            publish(FeedCollectJobState.RUNNING, runningMessage);
        }

        @Override
        public synchronized void onReady(int ready, int total) {
            if (stages.getLast().stage() == FeedCollectStage.METADATA) {
                readyCount = Math.clamp(ready, 0, targetCount);
                enter(FeedCollectStage.ANALYZE, runningMessage);
            }
        }

        /** 상태는 여기서 내지 않는다. 파이프라인은 실패한 영상마다 바로 이어서 진행 수(onProgress)를 낸다 */
        @Override
        public synchronized void onError(String reason) {
            pipelineErrorCount++;
            pipelineErrors.merge(new ErrorKey(stages.getLast().stage(), reason), 1, Integer::sum);
            pipelineErrorReasons = pipelineErrors.entrySet().stream()
                    .sorted(Map.Entry.<ErrorKey, Integer>comparingByValue(Comparator.reverseOrder()))
                    .limit(MAX_ERROR_REASONS_SHOWN)
                    .map(entry -> new ErrorReason(entry.getKey().stage(), entry.getKey().reason(), entry.getValue()))
                    .toList();
        }

        @Override
        public synchronized void onLog(String line) {
            if (!finished) {
                pusher.pushLog(new LogLine(stages.getLast().stage(), clock.instant(), line));
            }
        }

        private synchronized void fail(FeedPipelineRow row, String reason) {
            failedCount++;
            if (failed.size() < MAX_FAILED_SHOWN) {
                failed.add(new FailedRow(row.line(), row.platform(), row.externalId(), reason));
            }
        }
    }

    @Override
    public synchronized AdminFeedsResponse.Collect startCollect() {
        if (status.state().isActive()) {
            throw new BusinessException(FeedErrorCode.FEED_COLLECT_RUNNING);
        }
        Progress progress = new Progress(clock.instant());
        pusher.start();
        progress.enter(FeedCollectStage.SELECT, "수집할 영상을 고르는 중입니다.");
        AdminFeedsStatusResponse started = status;
        worker = Thread.ofPlatform().name("feed-collect").daemon(true).start(() -> run(progress));
        return AdminFeedsResponse.Collect.of(started);
    }

    @Override
    public AdminFeedsStatusResponse getCollectStatus() {
        return status;
    }

    @Override
    public SseEmitter subscribeCollectStatus() {
        return pusher.subscribe();
    }

    @Override
    public synchronized AdminFeedsThumbnailsCleanupResponse findOrphanThumbnails() {
        requireNotCollecting();
        List<String> files = thumbnailStorage.listFilenames();
        List<String> orphans = orphans(files);
        return new AdminFeedsThumbnailsCleanupResponse(files.size(), orphans.size(), orphans);
    }

    @Override
    public synchronized AdminFeedsThumbnailsCleanupResponse.Cleanup cleanupThumbnails() {
        requireNotCollecting();
        List<String> files = thumbnailStorage.listFilenames();
        List<String> deleted = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        for (String file : orphans(files)) {
            try {
                if (thumbnailStorage.delete(file)) {
                    deleted.add(file);
                }
            } catch (RuntimeException e) {
                log.warn("피드 썸네일을 지우지 못함 {}: {}", file, e.toString());
                failed.add(file);
            }
        }
        log.info("피드 썸네일 정리: 파일 {}, 지움 {}, 실패 {}", files.size(), deleted.size(), failed.size());
        return new AdminFeedsThumbnailsCleanupResponse.Cleanup(files.size(), deleted.size(), deleted, failed);
    }

    private void requireNotCollecting() {
        if (status.state().isActive()) {
            throw new BusinessException(FeedErrorCode.FEED_COLLECT_RUNNING);
        }
    }

    /** files 중 feeds.thumbnail(숨긴 피드 포함)에 없는 파일. files의 순서(이름 순)를 따른다 */
    private List<String> orphans(List<String> files) {
        Set<String> used = new HashSet<>(feedRepository.findAllThumbnails());
        return files.stream().filter(file -> !used.contains(file)).toList();
    }

    /** 서버를 끌 때 돌고 있는 작업을 깨워 멈추게 하고, 멈출 때까지 SHUTDOWN_WAIT만큼 기다린다 */
    @PreDestroy
    synchronized void shutdown() {
        if (worker == null) {
            return;
        }
        worker.interrupt();
        try {
            if (!worker.join(SHUTDOWN_WAIT)) {
                log.warn("피드 수집 작업이 {} 안에 멈추지 않았습니다", SHUTDOWN_WAIT);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** 파이프라인에 넘길 클러스터 이름: 최근에 만든 것부터(클래스 주석 2) */
    private List<String> promptClusterNames() {
        return clusterRepository.findAllByOrderByIdDesc().stream().map(Cluster::getName).toList();
    }

    private void run(Progress progress) {
        try {
            Map<FeedKey, FeedPipelineLink> targets = selectTargets(progress);
            log.info("피드 수집 시작: 순위 링크 {}, 영상 아님 {}, 이미 수집 {}, 대상 {}", progress.linkCount,
                    progress.unsupportedCount, progress.alreadyCollectedCount, progress.targetCount);
            if (targets.isEmpty()) {
                progress.publish(FeedCollectJobState.COMPLETED, "새로 수집할 영상이 없습니다.");
                return;
            }
            List<String> clusterNames = promptClusterNames();
            progress.enter(FeedCollectStage.METADATA, "파이프라인이 영상 " + targets.size()
                    + "건의 정보를 모으고 분석하는 중입니다.");
            FeedPipelineResult result = pipeline.collect(List.copyOf(targets.values()), clusterNames, progress);

            synchronized (progress) {
                progress.analyzedCount = progress.targetCount;
                progress.folder = result.folder();
                progress.pipelineErrorCount = result.errorCount();
                progress.rowCount = result.rows().size();
            }
            String saving = "결과(" + result.folder() + ")를 저장하는 중입니다.";
            progress.enter(FeedCollectStage.SAVE, saving);
            log.info("피드 수집 파이프라인 끝: {}, 줄 {}, 처리하지 못한 영상 {}", result.folder(), result.rows().size(),
                    result.errorCount());
            for (FeedPipelineRow row : result.rows()) {
                if (Thread.currentThread().isInterrupted()) {
                    stop(progress);
                    return;
                }
                importRow(result.folder(), row, targets, progress);
                progress.publish(FeedCollectJobState.RUNNING, saving);
            }
            progress.publish(FeedCollectJobState.COMPLETED, summary(progress));
            log.info("피드 수집 끝: {}, 저장 {}, 건너뜀 {}, 실패 {}, 새 클러스터 {}", result.folder(), progress.createdCount,
                    progress.skippedCount, progress.failedCount, progress.clusterCreatedCount);
        } catch (RuntimeException e) {
            if (Thread.currentThread().isInterrupted()) {
                stop(progress);
                return;
            }
            log.error("피드 수집 오류", e);
            progress.publish(FeedCollectJobState.FAILED, "피드 수집이 실패했습니다: " + e.getMessage());
        }
    }

    private static String summary(Progress progress) {
        StringBuilder message = new StringBuilder("피드 ").append(progress.createdCount).append("건을 저장했습니다.");
        if (progress.pipelineErrorCount > 0) {
            message.append(" 파이프라인이 처리하지 못한 영상 ").append(progress.pipelineErrorCount)
                    .append("건은 ").append(progress.folder).append("/errors.json에 이유가 있습니다.");
        }
        if (progress.failedCount > 0) {
            message.append(" 저장하지 못한 줄 ").append(progress.failedCount).append("건은 failed에 있습니다.");
        }
        return message.toString();
    }

    private void stop(Progress progress) {
        log.warn("피드 수집 중단: 서버 종료 (저장 {}/{})", progress.createdCount, progress.rowCount);
        progress.publish(FeedCollectJobState.STOPPED, "서버가 종료돼 멈췄습니다.");
    }

    /** 순위 링크에서 대상 영상을 고른다. 처음 나온 링크(최근 링크)의 값을 쓰고, 이미 피드에 있는 영상은 뺀다 */
    private Map<FeedKey, FeedPipelineLink> selectTargets(Progress progress) {
        List<RankingLinkSourceResponse> links = rankingService.getAllLinks();
        Map<FeedKey, FeedPipelineLink> targets = new LinkedHashMap<>();
        int unsupported = 0;
        for (RankingLinkSourceResponse link : links) {
            Optional<FeedSource> source = FeedSourceUrl.parse(link.url());
            if (source.isEmpty()) {
                unsupported++;
                continue;
            }
            FeedKey key = new FeedKey(source.get().platform(), source.get().externalId());
            targets.putIfAbsent(key, new FeedPipelineLink(key.platform(), key.externalId(), link.url(), link.title(),
                    link.description(), link.publishedAt()));
        }

        Map<FeedPlatform, List<String>> idsByPlatform = new EnumMap<>(FeedPlatform.class);
        targets.keySet().forEach(key ->
                idsByPlatform.computeIfAbsent(key.platform(), platform -> new ArrayList<>()).add(key.externalId()));
        int alreadyCollected = 0;
        for (Map.Entry<FeedPlatform, List<String>> entry : idsByPlatform.entrySet()) {
            List<String> ids = entry.getValue();
            for (int from = 0; from < ids.size(); from += EXISTING_LOOKUP_CHUNK) {
                List<String> chunk = ids.subList(from, Math.min(from + EXISTING_LOOKUP_CHUNK, ids.size()));
                for (Feed feed : feedRepository.findByPlatformAndExternalIdIn(entry.getKey(), chunk)) {
                    if (targets.remove(new FeedKey(feed.getPlatform(), feed.getExternalId())) != null) {
                        alreadyCollected++;
                    }
                }
            }
        }
        Map<FeedPlatform, Integer> targetsByPlatform = new EnumMap<>(FeedPlatform.class);
        targets.keySet().forEach(key -> targetsByPlatform.merge(key.platform(), 1, Integer::sum));
        synchronized (progress) {
            progress.linkCount = links.size();
            progress.unsupportedCount = unsupported;
            progress.alreadyCollectedCount = alreadyCollected;
            progress.targetCount = targets.size();
            progress.targetPlatforms = targetsByPlatform.entrySet().stream()
                    .map(entry -> new PlatformCount(entry.getKey(), entry.getValue())).toList();
        }
        return targets;
    }

    /** feed.csv 한 줄을 저장한다. 실패는 progress에 남기고 예외를 던지지 않는다 */
    private void importRow(String folder, FeedPipelineRow row, Map<FeedKey, FeedPipelineLink> targets,
                           Progress progress) {
        ParsedRow parsed;
        try {
            parsed = parse(row, targets);
        } catch (IllegalArgumentException e) {
            progress.fail(row, e.getMessage());
            return;
        }
        if (feedRepository.existsByPlatformAndExternalId(parsed.platform(), parsed.externalId())) {
            synchronized (progress) {
                progress.skippedCount++;
            }
            return;
        }
        String thumbnail = saveThumbnail(folder, row.thumbnailFile(), parsed);
        try {
            Integer createdClusters = transactionTemplate.execute(transaction -> save(parsed, thumbnail));
            synchronized (progress) {
                progress.createdCount++;
                progress.clusterCreatedCount += createdClusters == null ? 0 : createdClusters;
                if (thumbnail == null) {
                    progress.thumbnailMissingCount++;
                }
            }
        } catch (RuntimeException e) {
            log.warn("피드 저장 실패 {} {}: {}", parsed.platform(), parsed.externalId(), e.toString());
            progress.fail(row, "저장하지 못했습니다: " + e.getMessage());
        }
    }

    /** 피드를 저장하고 클러스터를 잇는다. 새로 만든 클러스터 수를 준다 */
    private int save(ParsedRow row, String thumbnail) {
        Feed feed = feedRepository.save(Feed.create(row.platform(), row.externalId(), row.format(), row.title(),
                row.profileName(), thumbnail, row.sourceUrl(), row.durationSeconds(), row.viewCount(),
                row.publishedAt()));
        int created = 0;
        for (FeedPipelineCluster element : row.clusters()) {
            Optional<Cluster> existing = clusterRepository.findByName(element.name());
            Cluster cluster;
            if (existing.isPresent()) {
                cluster = existing.get();
            } else {
                cluster = clusterRepository.save(Cluster.create(element.name()));
                created++;
            }
            feedClusterRepository.save(FeedCluster.create(feed.getId(), cluster.getId(), element.relevance()));
        }
        return created;
    }

    /**
     * 결과 폴더의 썸네일을 업로드 이미지 폴더의 feeds로 복사하고 파일명을 준다. 확장자가 가리키는 형식과 파일 앞부분이 맞아야 한다.
     * 파일이 없거나, 이미지가 아니거나, 저장하지 못하면 null(썸네일 없이 저장한다)
     */
    private String saveThumbnail(String folder, String thumbnailFile, ParsedRow row) {
        if (thumbnailFile == null || thumbnailFile.isBlank()) {
            return null;
        }
        String file = thumbnailFile.strip();
        int dot = file.lastIndexOf('.');
        String extension = dot < 0 ? "" : file.substring(dot + 1).toLowerCase(Locale.ROOT);
        Optional<byte[]> content = pipeline.readThumbnail(folder, file);
        if (content.isEmpty()) {
            log.warn("피드 썸네일 파일을 읽지 못함 {}/{}", folder, file);
            return null;
        }
        Optional<ImageType> type = ImageType.fromExtension(extension)
                .filter(candidate -> ImageType.detect(candidate.contentType(), content.get()).isPresent());
        if (type.isEmpty()) {
            log.warn("피드 썸네일이 이미지가 아님 {}/{}", folder, file);
            return null;
        }
        try {
            String filename = FeedThumbnailFilename.of(folder, row.platform(), row.externalId(), type.get().extension());
            thumbnailStorage.save(filename, content.get());
            return filename;
        } catch (RuntimeException e) {
            log.warn("피드 썸네일 저장 실패 {}/{}: {}", folder, file, e.toString());
            return null;
        }
    }

    /** 값을 검사하고 바꾼다. 틀리면 IllegalArgumentException(메시지가 failed의 reason이 된다) */
    private static ParsedRow parse(FeedPipelineRow row, Map<FeedKey, FeedPipelineLink> targets) {
        if (row.error() != null) {
            throw new IllegalArgumentException(row.error());
        }
        FeedPlatform platform = FeedPlatform.fromSlug(strip(row.platform()))
                .orElseThrow(() -> new IllegalArgumentException("platform 값이 올바르지 않습니다: " + row.platform()));
        String externalId = strip(row.externalId());
        if (!EXTERNAL_ID.matcher(externalId).matches()) {
            throw new IllegalArgumentException("external_id 값이 올바르지 않습니다: " + row.externalId());
        }
        if (!targets.containsKey(new FeedKey(platform, externalId))) {
            throw new IllegalArgumentException("이번 수집에서 넘긴 영상이 아닙니다.");
        }
        FeedFormat format;
        try {
            format = FeedFormat.valueOf(strip(row.format()));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("format 값이 올바르지 않습니다: " + row.format());
        }
        if (strip(row.title()).isEmpty()) {
            throw new IllegalArgumentException("title이 비어 있습니다.");
        }
        String sourceUrl = strip(row.sourceUrl());
        if (!sourceUrl.startsWith("https://") && !sourceUrl.startsWith("http://")) {
            throw new IllegalArgumentException("source_url이 주소가 아닙니다: " + row.sourceUrl());
        }
        if (sourceUrl.length() > Feed.URL_MAX_LENGTH) {
            throw new IllegalArgumentException("source_url이 " + Feed.URL_MAX_LENGTH + "자보다 깁니다.");
        }
        List<FeedPipelineCluster> clusters = parseClusters(row.clusters());
        Long duration = parseLong(row.durationSeconds(), "duration_seconds");
        if (duration != null && duration > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("duration_seconds 값이 너무 큽니다: " + row.durationSeconds());
        }
        return new ParsedRow(platform, externalId, format, row.title(), row.profileName(), sourceUrl,
                duration == null ? null : duration.intValue(), parseLong(row.viewCount(), "view_count"),
                parseDateTime(row.publishedAt()), clusters);
    }

    /**
     * 이름은 Cluster.normalizeName으로 다듬고 쓸 수 없는 이름(비었거나 너무 김)은 뺀다. 같은 이름은 높은 연관도 하나만 두고,
     * 연관도 높은 순(같으면 먼저 나온 순)으로 FeedCluster.MAX_PER_FEED개까지 준다.
     * 형식이 틀렸거나(null) 연관도가 1~100이 아니면 IllegalArgumentException
     */
    private static List<FeedPipelineCluster> parseClusters(List<FeedPipelineCluster> clusters) {
        if (clusters == null) {
            throw new IllegalArgumentException("clusters가 이름과 연관도(name, relevance)의 JSON 배열이 아닙니다.");
        }
        Map<String, Integer> best = new LinkedHashMap<>();
        for (FeedPipelineCluster cluster : clusters) {
            if (!FeedCluster.isValidRelevance(cluster.relevance())) {
                throw new IllegalArgumentException("clusters의 연관도가 " + FeedCluster.RELEVANCE_MIN + "~"
                        + FeedCluster.RELEVANCE_MAX + "가 아닙니다: " + cluster.relevance());
            }
            Cluster.normalizeName(cluster.name()).ifPresent(name -> best.merge(name, cluster.relevance(), Math::max));
        }
        return best.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(FeedCluster.MAX_PER_FEED)
                .map(entry -> new FeedPipelineCluster(entry.getKey(), entry.getValue()))
                .toList();
    }

    private static String strip(String value) {
        return value == null ? "" : value.strip();
    }

    /** 빈 칸이면 null. 0 이상의 정수가 아니면 IllegalArgumentException */
    private static Long parseLong(String value, String column) {
        String text = strip(value);
        if (text.isEmpty()) {
            return null;
        }
        try {
            long number = Long.parseLong(text);
            if (number < 0) {
                throw new NumberFormatException();
            }
            return number;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(column + " 값이 0 이상의 정수가 아닙니다: " + value);
        }
    }

    /** 빈 칸이면 null. 한국 시각 ISO 형식(예: 2026-12-06T15:30:00)이 아니면 IllegalArgumentException */
    private static LocalDateTime parseDateTime(String value) {
        String text = strip(value);
        if (text.isEmpty()) {
            return null;
        }
        try {
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("published_at 값이 날짜 형식(예: 2026-12-06T15:30:00)이 아닙니다: " + value);
        }
    }
}
