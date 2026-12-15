package com.trendizm.backend.lookup.application.port.in;

import com.trendizm.backend.lookup.application.dto.LookupMemesThumbnailResponse;
import com.trendizm.backend.lookup.application.event.MemeCreatedEvent;
import com.trendizm.backend.lookup.application.event.MemeDeletedEvent;
import com.trendizm.backend.lookup.application.port.MemeThumbnailService;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.application.port.out.external.ThumbnailStorage;
import com.trendizm.backend.lookup.application.port.out.external.WebImageClient;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.vo.SourceUrl;
import jakarta.annotation.PreDestroy;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 썸네일 채우기는 외부 접속(최대 수 초)이 있어서 문서 작성 요청과 분리한다.
 * - 문서 작성 트랜잭션이 커밋된 뒤에(AFTER_COMMIT) 썸네일 전용 스레드에서 실행한다. 작성 응답이 느려지지 않고,
 *   외부 접속 중에 DB 연결을 잡고 있지 않으며, 실패해도 문서 작성에는 영향이 없다.
 *   공용 @Async 실행기(활동 기록과 같이 쓰는 기본 실행기)에는 넣지 않는다. 느린 출처가 그 스레드를 붙잡으면 활동 기록까지 멈춘다.
 * - 전용 실행기는 Spring 빈으로 등록하지 않는다. 등록하면 기본 실행기(applicationTaskExecutor)가 만들어지지 않는다.
 *   스레드는 2개이고, 대기열이 차면 그 작업은 로그만 남기고 버린다. 서버를 끌 때는 진행 중인 외부 접속을 기다리지 않는다.
 * - 외부 접속은 트랜잭션 밖에서 하고(NOT_SUPPORTED), 파일명 기록만 짧은 트랜잭션으로 한다.
 * - trendizm.thumbnail.fetch-enabled=false면 문서가 만들어져도 채우지 않는다. 테스트에서 실제 외부 접속을 막는 데 쓴다.
 */
@Slf4j
@Service
@Transactional(readOnly = true)
public class MemeThumbnailServiceImpl implements MemeThumbnailService {

    /** 썸네일 전용 스레드가 기다리게 둘 수 있는 최대 작업 수 */
    static final int MAX_QUEUE = 1_000;

    private final MemeRepository memeRepository;
    private final WebImageClient webImageClient;
    private final ThumbnailStorage thumbnailStorage;
    private final TransactionTemplate transactionTemplate;
    private final ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

    @Value("${trendizm.thumbnail.fetch-enabled:true}")
    private boolean fetchEnabled;

    public MemeThumbnailServiceImpl(MemeRepository memeRepository,
                                    WebImageClient webImageClient,
                                    ThumbnailStorage thumbnailStorage,
                                    TransactionTemplate transactionTemplate) {
        this.memeRepository = memeRepository;
        this.webImageClient = webImageClient;
        this.thumbnailStorage = thumbnailStorage;
        this.transactionTemplate = transactionTemplate;
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(MAX_QUEUE);
        executor.setThreadNamePrefix("meme-thumbnail-");
        executor.setRejectedExecutionHandler((task, pool) ->
                log.warn("썸네일 대기열이 가득 차서 작업 하나를 버림"));
        // 서버를 끌 때 외부 접속을 기다리지 않는다. 못 받은 썸네일은 비워 두고, 관리자가 다시 받을 수 있다
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void onMemeCreated(MemeCreatedEvent event) {
        if (!fetchEnabled) {
            return;
        }
        executor.execute(() -> {
            log.info("썸네일 채우기 memeId={} thread={}", event.memeId(), Thread.currentThread().getName());
            fillThumbnail(event.memeId());
        });
    }

    /**
     * 지운 문서의 이미지 파일을 지운다. 실패해도 문서는 이미 지워졌으므로 기록만 한다.
     * 금방 끝나는 로컬 파일 작업이라 썸네일 받기용 전용 실행기(느린 외부 접속, 넘치면 버림) 뒤에 세우지 않고 공용 @Async로 한다.
     * 전용 실행기에 넣으면 대기열이 차거나 서버를 끌 때 지우기가 사라져, 아무도 지우지 않는 파일이 남는다
     */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void onMemeDeleted(MemeDeletedEvent event) {
        try {
            thumbnailStorage.delete(event.thumbnail());
        } catch (RuntimeException e) {
            log.warn("썸네일 삭제 실패 memeId={} thumbnail={}", event.memeId(), event.thumbnail(), e);
        }
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void fillThumbnail(Long memeId) {
        try {
            Optional<Meme> meme = memeRepository.findById(memeId).filter(found -> found.getThumbnail() == null);
            if (meme.isEmpty()) {
                return;
            }
            String sourceUrl = meme.get().getSourceUrl();
            Optional<String> filename = fetchAndStore(sourceUrl);
            if (filename.isEmpty()) {
                log.info("썸네일 없음 memeId={} source={}", memeId, sourceUrl);
                return;
            }
            boolean recorded = Boolean.TRUE.equals(transactionTemplate.execute(status -> {
                Optional<Meme> found = memeRepository.findByIdForUpdate(memeId).filter(target -> !target.isDeleted());
                found.ifPresent(target -> target.changeThumbnail(filename.get()));
                return found.isPresent();
            }));
            if (!recorded) {
                // 이미지를 받는 사이 만든 사람이 문서를 지웠다. 아무도 쓰지 않을 파일을 남기지 않는다
                thumbnailStorage.delete(filename.get());
            }
        } catch (RuntimeException e) {
            // 비동기라 호출한 쪽에 전달되지 않는다. 썸네일은 없어도 되므로 기록만 한다
            log.warn("썸네일 저장 실패 memeId={}", memeId, e);
        }
    }

    /** 파일만 읽으므로 DB 트랜잭션을 열지 않는다 */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public Optional<LookupMemesThumbnailResponse> getThumbnail(String filename) {
        return thumbnailStorage.load(filename)
                .map(image -> new LookupMemesThumbnailResponse(image.content(), image.type().contentType()));
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public Optional<String> saveFromSource(String sourceUrl) {
        return fetchAndStore(sourceUrl);
    }

    /** 유튜브 썸네일 주소가 있으면 그 이미지를, 없으면 페이지의 대표 이미지(og:image 등)를 받아 저장한다 */
    private Optional<String> fetchAndStore(String sourceUrl) {
        return SourceUrl.youtubeThumbnail(sourceUrl)
                .or(() -> webImageClient.findImageUrl(sourceUrl))
                .flatMap(webImageClient::download)
                .map(image -> thumbnailStorage.save(image.content(), image.type()));
    }
}
