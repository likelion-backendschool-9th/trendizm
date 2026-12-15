package com.trendizm.backend.ranking.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.web.ImageType;
import com.trendizm.backend.ranking.application.dto.AdminRankingsLinkThumbnailResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsSnapshotsRankedResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsSnapshotsRankedResponse.FailedLink;
import com.trendizm.backend.ranking.application.exception.RankingErrorCode;
import com.trendizm.backend.ranking.application.port.RankingThumbnailService;
import com.trendizm.backend.ranking.application.port.in.lib.RankingThumbnailFilename;
import com.trendizm.backend.ranking.application.port.out.RankingLinkRepository;
import com.trendizm.backend.ranking.application.port.out.RankingRepository;
import com.trendizm.backend.ranking.application.port.out.RankingTabRepository;
import com.trendizm.backend.ranking.application.port.out.external.DownloadedThumbnail;
import com.trendizm.backend.ranking.application.port.out.external.LinkThumbnailPipeline;
import com.trendizm.backend.ranking.application.port.out.external.RankedLink;
import com.trendizm.backend.ranking.application.port.out.external.RankingThumbnailStorage;
import com.trendizm.backend.ranking.application.port.out.external.ThumbnailImageDownloader;
import com.trendizm.backend.ranking.domain.entity.TrendRanking;
import com.trendizm.backend.ranking.domain.entity.TrendRankingCategory;
import com.trendizm.backend.ranking.domain.entity.TrendRankingLink;
import com.trendizm.backend.ranking.domain.enums.Platform;
import com.trendizm.backend.ranking.domain.enums.ThumbnailRefreshState;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 순위 링크 썸네일 갱신. 링크의 대표 이미지 주소를 찾고, 이미지를 받아 업로드 이미지 폴더의 thumbs에 저장한 뒤
 * 그 파일명(RankingThumbnailFilename)을 thumbnail 칼럼에 넣는다. 화면은 /images/thumbs/{파일명}으로 불러온다.
 * 작업 하나는 관리자가 고른 플랫폼 하나만 한다. 이미지 주소는 그 플랫폼의 썸네일 파이프라인(Platform.getSnapshotPipeline(),
 * LinkThumbnailPipeline)을 한 번 실행해 게시물 주소를 모두 넘겨 찾는다. 파이프라인이 없는 플랫폼(지금은 Threads·X)은
 * 시작하지 않는다(400).
 * 플랫폼의 이미지 주소는 며칠 뒤 만료되지만 저장한 파일은 남으므로, 파일이 이미 있는 링크는 다시 받지 않는다.
 * 파이프라인이 몇 분 걸리고 이미지를 수백 건 받으므로 요청 스레드가 아니라 플랫폼마다 따로 만든 작업 스레드에서 실행한다.
 * - 작업 스레드는 Spring 빈(Executor)으로 등록하지 않는다. 등록하면 Spring Boot가 기본 실행기(applicationTaskExecutor)를
 *   만들지 않는다(notification NotificationDispatcher와 같은 이유).
 * - 플랫폼마다 작업이 하나씩 따로 돈다. 같은 플랫폼의 작업이 실행 중일 때 다시 시작하면 409이고, 다른 플랫폼은 바로 시작한다.
 *   플랫폼이 다르면 대상 링크, 저장 파일명(RankingThumbnailFilename에 플랫폼이 들어간다), 파이프라인 실행이 모두 달라 서로 겹치지 않는다.
 * - 작업 상태는 플랫폼마다 메모리에만 둔다. 서버를 다시 켜면 IDLE로 돌아가고, 진행 중이던 작업은 멈춘다(그때까지 받은 썸네일은 저장돼 있다).
 * - 작업 스레드는 프록시를 거치지 않고 run()을 부르므로 클래스의 readOnly 트랜잭션이 걸리지 않는다. 외부 접속 중에는
 *   DB 연결을 잡지 않고, 조회는 저장소 메서드의 트랜잭션으로, 저장은 링크마다 짧은 트랜잭션(transactionTemplate)으로 한다.
 */
@Slf4j
@Service
@Transactional(readOnly = true)
public class RankingThumbnailServiceImpl implements RankingThumbnailService {

    /**
     * 서버를 끌 때 작업 스레드가 멈추기를 기다리는 최대 시간. 파이프라인 실행 중이면 Python이 SIGTERM을 받고
     * 외부 API로 시작한 실행을 중단할 시간(PythonLinkThumbnailPipeline.TERMINATE_GRACE)을 준다. 기다리지 않으면 JVM이 먼저 끝나
     * Python이 강제 종료되고 외부 API로 시작한 실행은 계속 돈다
     */
    static final Duration SHUTDOWN_WAIT = Duration.ofSeconds(8);

    /** 직접 올리는 썸네일의 최대 크기. 받아 오는 이미지의 한도(HttpThumbnailImageDownloader.MAX_IMAGE_BYTES)와 같다 */
    static final int MAX_UPLOAD_BYTES = 5 * 1024 * 1024;

    private final RankingLinkRepository linkRepository;
    private final RankingRepository rankingRepository;
    private final RankingTabRepository tabRepository;
    private final LinkThumbnailPipeline pipeline;
    private final ThumbnailImageDownloader downloader;
    private final RankingThumbnailStorage storage;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    /** 플랫폼별 지금 상태. 작업 스레드가 바뀔 때마다 새 record로 바꿔 끼우고, 조회는 읽기만 한다. 없으면 IDLE */
    private final Map<Platform, AdminRankingsSnapshotsRankedResponse> statuses = new ConcurrentHashMap<>();
    /** 플랫폼별 마지막 작업 스레드. 서버를 끌 때 멈추게 한다. 시작·종료(synchronized)에서만 쓴다 */
    private final Map<Platform, Thread> workers = new EnumMap<>(Platform.class);

    public RankingThumbnailServiceImpl(RankingLinkRepository linkRepository, RankingRepository rankingRepository,
                                       RankingTabRepository tabRepository, LinkThumbnailPipeline pipeline,
                                       ThumbnailImageDownloader downloader, RankingThumbnailStorage storage,
                                       TransactionTemplate transactionTemplate, Clock clock) {
        this.linkRepository = linkRepository;
        this.rankingRepository = rankingRepository;
        this.tabRepository = tabRepository;
        this.pipeline = pipeline;
        this.downloader = downloader;
        this.storage = storage;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    /** 같은 게시물이 여러 순위에 걸려 있으면 한 번만 받는다 */
    private record PostKey(Platform platform, String url) {
    }

    /** 작업 스레드만 쓰는 진행 상황. publish로 AdminRankingsSnapshotsRankedResponse를 만들어 그 플랫폼의 상태(statuses)에 넣는다 */
    private final class Progress {
        private final Platform platform;
        private final Instant startedAt;
        private int targetCount;
        private int processedCount;
        private int updatedCount;
        private int skippedCount;
        private final List<FailedLink> failed = new ArrayList<>();
        /** 실패한 파이프라인. 끝났을 때(COMPLETED) message로 알린다 */
        private final List<String> pipelineErrors = new ArrayList<>();

        private Progress(Platform platform, Instant startedAt) {
            this.platform = platform;
            this.startedAt = startedAt;
        }

        private void publish(ThumbnailRefreshState state, String message) {
            Instant finishedAt = state.isActive() ? null : clock.instant();
            statuses.put(platform, new AdminRankingsSnapshotsRankedResponse(state, platform.name(), startedAt, finishedAt, targetCount,
                    processedCount, updatedCount, skippedCount, failed.size(), message, List.copyOf(failed)));
        }
    }

    /** 같은 플랫폼의 시작이 겹치지 않게 synchronized로 막는다. 다른 플랫폼은 확인만 하고 바로 시작한다 */
    @Override
    public synchronized AdminRankingsSnapshotsRankedResponse startRefresh(String platformSlug) {
        Platform platform = Platform.fromSlug(platformSlug)
                .orElseThrow(() -> new BusinessException(RankingErrorCode.RANKING_PLATFORM_NOT_FOUND));
        if (platform.getSnapshotPipeline() == null) {
            throw new BusinessException(RankingErrorCode.RANKING_THUMBNAIL_PIPELINE_UNSUPPORTED);
        }
        if (statusOf(platform).state().isActive()) {
            throw new BusinessException(RankingErrorCode.RANKING_THUMBNAIL_REFRESH_RUNNING);
        }
        Progress progress = new Progress(platform, clock.instant());
        progress.publish(ThumbnailRefreshState.RUNNING, null);
        AdminRankingsSnapshotsRankedResponse started = statusOf(platform);
        workers.put(platform, Thread.ofPlatform().name("ranking-thumbnail-refresh-" + platform.name()).daemon(true)
                .start(() -> run(progress)));
        return started;
    }

    @Override
    public List<AdminRankingsSnapshotsRankedResponse> getRefreshStatuses() {
        return Arrays.stream(Platform.values())
                .filter(platform -> platform.getSnapshotPipeline() != null)
                .map(this::statusOf)
                .toList();
    }

    private AdminRankingsSnapshotsRankedResponse statusOf(Platform platform) {
        return statuses.getOrDefault(platform, AdminRankingsSnapshotsRankedResponse.idle(platform.name()));
    }

    /**
     * 파일명에는 그 링크의 스냅샷 수집 시각·카테고리·키워드·표시 순서와 링크 id, 올린 시각이 들어간다(RankingThumbnailFilename.uploaded).
     * 예전 파일은 지우지 않는다. 썸네일 받아오기가 받은 파일도 지우지 않고 그대로 두는 것과 같다
     */
    @Override
    @Transactional
    public AdminRankingsLinkThumbnailResponse uploadThumbnail(Long linkId, String contentType, byte[] content) {
        if (content.length > MAX_UPLOAD_BYTES) {
            throw new BusinessException(RankingErrorCode.RANKING_THUMBNAIL_TOO_LARGE);
        }
        ImageType type = ImageType.detect(contentType, content)
                .orElseThrow(() -> new BusinessException(RankingErrorCode.RANKING_THUMBNAIL_INVALID));
        TrendRankingLink link = linkRepository.findById(linkId)
                .orElseThrow(() -> new BusinessException(RankingErrorCode.RANKING_LINK_NOT_FOUND));
        TrendRanking ranking = rankingRepository.findById(link.getRankingId())
                .orElseThrow(() -> new BusinessException(RankingErrorCode.RANKING_LINK_NOT_FOUND));
        // 카테고리는 순위가 id로만 가리킨다. 없으면 파일명에만 쓰는 값이라 이름 규칙의 빈 값(category)으로 둔다
        String categorySlug = tabRepository.findById(ranking.getCategoryId())
                .map(TrendRankingCategory::getSlug)
                .orElse(null);
        String filename = RankingThumbnailFilename.uploaded(ranking.getCollectedAt(), ranking.getPlatform(), categorySlug,
                ranking.getKeyword(), link.getSortOrder(), link.getId(),
                LocalDateTime.ofInstant(clock.instant(), TrendRanking.COLLECTED_AT_ZONE), type.extension());
        storage.save(filename, content);
        link.changeThumbnail(filename);
        return AdminRankingsLinkThumbnailResponse.from(link);
    }

    /**
     * 저장한 파일명은 링크마다 따로라서(받아오기는 겹치면 링크 id를 붙이고, 직접 올리기는 링크 id와 시각을 붙인다)
     * 지워도 다른 링크의 썸네일은 그대로다. 파일을 지우지 못하면 예외가 나고 트랜잭션이 되돌아가 thumbnail도 그대로 남는다
     */
    @Override
    @Transactional
    public AdminRankingsLinkThumbnailResponse deleteThumbnail(Long linkId) {
        TrendRankingLink link = linkRepository.findById(linkId)
                .orElseThrow(() -> new BusinessException(RankingErrorCode.RANKING_LINK_NOT_FOUND));
        String thumbnail = link.getThumbnail();
        link.changeThumbnail(null);
        if (RankingThumbnailFilename.isStoredFilename(thumbnail)) {
            storage.delete(thumbnail);
        }
        return AdminRankingsLinkThumbnailResponse.from(link);
    }

    /** 서버를 끌 때 돌고 있는 작업을 모두 깨워 멈추게 하고, 다 멈출 때까지 모두 합쳐 SHUTDOWN_WAIT만큼 기다린다 */
    @PreDestroy
    synchronized void shutdown() {
        workers.values().forEach(Thread::interrupt);
        long deadline = System.nanoTime() + SHUTDOWN_WAIT.toNanos();
        try {
            for (Map.Entry<Platform, Thread> worker : workers.entrySet()) {
                Duration left = Duration.ofNanos(Math.max(0, deadline - System.nanoTime()));
                if (!worker.getValue().join(left)) {
                    log.warn("{} 순위 링크 썸네일 작업이 {} 안에 멈추지 않았습니다", worker.getKey().getLabel(), SHUTDOWN_WAIT);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 1. 대상 링크를 고른다(RankingLinkRepository.findRankedLinks, GET /api/rankings와 같은 범위 중 고른 플랫폼).
     * 2. 그 플랫폼의 파이프라인을 한 번 실행해 이미지 주소를 찾는다(runPipeline).
     * 3. 링크를 카테고리(id 순) → 순위(1위부터) → 링크(sortOrder 순)로 한 건씩 차례로 처리한다.
     *    중간에 멈춰도 순위가 높은 링크부터 처리돼 있도록 이 순서로 한다.
     *    - thumbnail에 저장한 파일명이 있고 그 파일이 있으면 건너뛴다(skipped).
     *    - 같은 게시물을 이번에 이미 받았으면 그 파일을 이 링크의 파일명으로 복사한다.
     *    - 아니면 파이프라인이 찾은 이미지를 받아 저장한 뒤 파일명을 thumbnail에 넣는다(링크마다 바로, 변경 감지).
     *    - 찾지 못하거나 받지 못하면 thumbnail을 그대로 두고 failed에 넣는다.
     *    - 작업 중에 관리자가 그 링크의 썸네일을 직접 올렸으면 덮어쓰지 않고 skipped로 센다(saveThumbnail).
     * 서버가 종료돼 작업 스레드가 인터럽트되면 다음 링크 앞에서 멈춘다(STOPPED).
     */
    private void run(Progress progress) {
        try {
            // 쿼리는 카테고리 → 순위 → sortOrder 순이다. 플랫폼으로 걸러도 그 순서가 유지된다
            List<RankedLink> targets = linkRepository.findRankedLinks().stream()
                    .filter(link -> link.platform() == progress.platform)
                    .toList();
            progress.targetCount = targets.size();
            progress.publish(ThumbnailRefreshState.RUNNING, null);
            log.info("{} 순위 링크 썸네일 갱신 시작: 대상 {}", progress.platform.getLabel(), targets.size());

            Map<String, String> imageUrls = runPipeline(progress.platform, targets, progress);
            Map<PostKey, String> savedFiles = new HashMap<>();
            Set<PostKey> failedPosts = new HashSet<>();
            for (RankedLink target : targets) {
                if (Thread.currentThread().isInterrupted()) {
                    stop(progress, "서버가 종료돼 멈췄습니다.");
                    return;
                }
                process(target, imageUrls, savedFiles, failedPosts, progress);
                progress.processedCount++;
                progress.publish(ThumbnailRefreshState.RUNNING, null);
            }
            progress.publish(ThumbnailRefreshState.COMPLETED,
                    progress.pipelineErrors.isEmpty() ? null : String.join(" / ", progress.pipelineErrors));
            log.info("{} 순위 링크 썸네일 갱신 끝: 대상 {}, 저장 {}, 건너뜀 {}, 실패 {}", progress.platform.getLabel(),
                    progress.targetCount, progress.updatedCount, progress.skippedCount, progress.failed.size());
        } catch (RuntimeException e) {
            log.error("순위 링크 썸네일 갱신 오류", e);
            progress.publish(ThumbnailRefreshState.FAILED, "예상하지 못한 오류로 멈췄습니다: " + e);
        }
    }

    /**
     * 그 플랫폼의 파이프라인을 실행해 게시물 주소 → 이미지 주소를 받는다. 실행 중에는 상태 message에 단계를 보여 준다.
     * 저장한 파일이 있는 링크(건너뜀)의 주소는 넘기지 않고, 같은 게시물은 한 번만 넘긴다.
     * 실행이 실패하면 빈 결과(이 플랫폼의 링크는 모두 찾지 못한 것으로 본다)이고, 끝났을 때 message로 알린다.
     */
    private Map<String, String> runPipeline(Platform platform, List<RankedLink> links, Progress progress) {
        List<String> postUrls = links.stream()
                .filter(link -> !hasStoredFile(link))
                .map(RankedLink::url)
                .distinct()
                .toList();
        if (postUrls.isEmpty()) {
            return Map.of();
        }
        String pipelineFile = platform.getSnapshotPipeline();
        progress.publish(ThumbnailRefreshState.RUNNING, platform.getLabel() + " 게시물 " + postUrls.size()
                + "건의 이미지 주소를 찾는 중입니다(" + pipelineFile + ").");
        log.info("{} 썸네일 파이프라인 실행: {}, 게시물 {}건", platform.getLabel(), pipelineFile, postUrls.size());
        try {
            Map<String, String> imageUrls = pipeline.findImageUrls(platform, postUrls);
            log.info("{} 썸네일 파이프라인 끝: 게시물 {}건 중 {}건 찾음", platform.getLabel(), postUrls.size(), imageUrls.size());
            return imageUrls;
        } catch (RuntimeException e) {
            // 서버 종료로 멈췄으면 run이 다음 링크 앞에서 STOPPED로 남긴다
            if (!Thread.currentThread().isInterrupted()) {
                log.error("{} 썸네일 파이프라인 실패: {}", platform.getLabel(), pipelineFile, e);
                progress.pipelineErrors.add(platform.getLabel() + " 썸네일 파이프라인(" + pipelineFile + ") 실패: "
                        + e.getMessage());
            }
            return Map.of();
        } finally {
            progress.publish(ThumbnailRefreshState.RUNNING, null);
        }
    }

    /** thumbnail에 저장한 파일명이 있고 그 파일이 있으면 true */
    private boolean hasStoredFile(RankedLink link) {
        return RankingThumbnailFilename.isStoredFilename(link.thumbnail()) && storage.exists(link.thumbnail());
    }

    /** 링크 하나를 처리한다. imageUrls는 이 플랫폼 파이프라인의 결과(게시물 주소 → 이미지 주소) */
    private void process(RankedLink target, Map<String, String> imageUrls, Map<PostKey, String> savedFiles,
                         Set<PostKey> failedPosts, Progress progress) {
        if (hasStoredFile(target)) {
            progress.skippedCount++;
            return;
        }
        PostKey post = new PostKey(target.platform(), target.url());
        String savedFile = savedFiles.get(post);
        if (savedFile != null) {
            String filename = filename(target, RankingThumbnailFilename.extensionOf(savedFile));
            storage.copy(savedFile, filename);
            recordResult(target, filename, progress);
            return;
        }
        if (failedPosts.contains(post)) {
            recordResult(target, null, progress);
            return;
        }

        Optional<DownloadedThumbnail> image = Optional.ofNullable(imageUrls.get(post.url())).flatMap(this::download);
        if (image.isEmpty()) {
            failedPosts.add(post);
            recordResult(target, null, progress);
            return;
        }
        String filename = filename(target, image.get().type().extension());
        storage.save(filename, image.get().content());
        if (recordResult(target, filename, progress)) {
            savedFiles.put(post, filename);
        }
    }

    /**
     * filename이 있으면 thumbnail에 저장하고 updated로 센다. 그 사이 관리자가 썸네일을 직접 올렸으면 덮어쓰지 않고 skipped로,
     * filename이 없거나 그 사이 링크가 지워졌으면 failed로 센다. 저장했으면 true
     */
    private boolean recordResult(RankedLink target, String filename, Progress progress) {
        SaveResult result = filename == null ? SaveResult.FAILED : saveThumbnail(target, filename);
        switch (result) {
            case SAVED -> progress.updatedCount++;
            case CHANGED -> progress.skippedCount++;
            case FAILED -> progress.failed.add(new FailedLink(target.linkId(), target.platform().name(), target.url()));
        }
        return result == SaveResult.SAVED;
    }

    /**
     * 이 링크의 파일명(RankingThumbnailFilename.of). 편집판에서 순위·링크 순서·키워드를 고치면 같은 이름을 다른 링크가
     * 이미 쓰고 있을 수 있다. 예: 1번째 링크와 2번째 링크를 바꾸면, 썸네일이 없던 링크가 새로 1번째가 되어 원래 1번째 링크의 이름을 받는다.
     * 그 파일을 덮어쓰지 않게, 그때는 링크 id를 붙인 이름(RankingThumbnailFilename.forLink)을 쓴다
     */
    private String filename(RankedLink target, String extension) {
        String filename = RankingThumbnailFilename.of(target.collectedAt(), target.platform(), target.categorySlug(),
                target.keyword(), target.sortOrder(), extension);
        if (!linkRepository.existsByThumbnailAndIdNot(filename, target.linkId())) {
            return filename;
        }
        return RankingThumbnailFilename.forLink(target.collectedAt(), target.platform(), target.categorySlug(),
                target.keyword(), target.sortOrder(), target.linkId(), extension);
    }

    /** 이미지를 받는다. 예상하지 못한 예외면 empty */
    private Optional<DownloadedThumbnail> download(String imageUrl) {
        try {
            return downloader.download(imageUrl);
        } catch (RuntimeException e) {
            log.warn("썸네일 이미지 받기 실패 {}: {}", imageUrl, e.toString());
            return Optional.empty();
        }
    }

    /** 썸네일 파일명 저장 결과 */
    private enum SaveResult {
        SAVED,
        /** 작업을 시작한 뒤 thumbnail이 바뀌었다(관리자가 직접 올림). 덮어쓰지 않았다 */
        CHANGED,
        /** 링크가 지워졌거나 받은 이미지가 없다 */
        FAILED
    }

    /**
     * 링크 하나의 썸네일 파일명을 짧은 트랜잭션으로 저장한다. 작업은 몇 분 걸리고 대상 링크는 시작할 때 읽어 두므로,
     * 그 사이 관리자가 썸네일을 직접 올렸으면 thumbnail이 처음 읽은 값(target.thumbnail())과 달라진다. 그때는 덮어쓰지 않는다
     */
    private SaveResult saveThumbnail(RankedLink target, String filename) {
        SaveResult result = transactionTemplate.execute(transaction -> linkRepository.findById(target.linkId())
                .map(link -> {
                    if (!Objects.equals(link.getThumbnail(), target.thumbnail())) {
                        return SaveResult.CHANGED;
                    }
                    link.changeThumbnail(filename);
                    return SaveResult.SAVED;
                })
                .orElse(SaveResult.FAILED));
        return result == null ? SaveResult.FAILED : result;
    }

    private void stop(Progress progress, String message) {
        log.warn("순위 링크 썸네일 갱신 중단: {} (처리 {}/{}, 저장 {})",
                message, progress.processedCount, progress.targetCount, progress.updatedCount);
        progress.publish(ThumbnailRefreshState.STOPPED, message);
    }
}
