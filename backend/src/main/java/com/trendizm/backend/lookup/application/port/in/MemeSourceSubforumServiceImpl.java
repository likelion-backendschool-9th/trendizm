package com.trendizm.backend.lookup.application.port.in;

import com.trendizm.backend.lookup.application.event.MemeCreatedEvent;
import com.trendizm.backend.lookup.application.port.MemeSourceSubforumService;
import com.trendizm.backend.lookup.application.port.in.lib.SourceSubforumRules;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.application.port.out.external.PageTitle;
import com.trendizm.backend.lookup.application.port.out.external.WebPageTitleClient;
import com.trendizm.backend.lookup.domain.entity.Meme;
import jakarta.annotation.PreDestroy;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 게시판 채우기는 외부 접속(최대 수 초)이 있어서 문서 작성 요청과 분리한다.
 * - 문서 작성 트랜잭션이 커밋된 뒤에(AFTER_COMMIT) 게시판 전용 스레드에서 실행한다. 작성 응답이 느려지지 않고,
 *   외부 접속 중에 DB 연결을 잡고 있지 않으며, 실패해도 문서 작성에는 영향이 없다.
 *   공용 @Async 실행기에는 넣지 않는다. 느린 출처가 그 스레드를 붙잡으면 다른 작업까지 멈춘다.
 * - 전용 실행기는 Spring 빈으로 등록하지 않는다. 등록하면 기본 실행기(applicationTaskExecutor)가 만들어지지 않는다.
 *   스레드는 1개이고, 대기열이 차면 그 작업은 로그만 남기고 버린다. 서버를 끌 때는 진행 중인 외부 접속을 기다리지 않는다.
 * - 외부 접속은 트랜잭션 밖에서 하고(NOT_SUPPORTED), 이름 기록만 짧은 트랜잭션으로 한다.
 * - 받을 페이지는 SourceSubforumRules.pageUrl이 정한다. 보통 출처 글로 만든 게시판 목록 주소(SourcePost.boardUrl)이고,
 *   게시판을 모르는 네이트판·블라인드·무코는 글 페이지에서 게시판 id와 이름을 함께 읽는다.
 *   게시판을 모르는 출처(짧은 주소, 커뮤니티가 아닌 출처)와 규칙이 없는 사이트는 채우지 않는다.
 * - trendizm.lookup.source-subforum.fetch-enabled=false면 문서가 만들어져도 채우지 않는다. 테스트에서 실제 외부 접속을 막는 데 쓴다.
 */
@Slf4j
@Service
@Transactional(readOnly = true)
public class MemeSourceSubforumServiceImpl implements MemeSourceSubforumService {

    /** 게시판 전용 스레드가 기다리게 둘 수 있는 최대 작업 수. 썸네일 대기열과 같다 */
    static final int MAX_QUEUE = 1_000;

    private final MemeRepository memeRepository;
    private final WebPageTitleClient webPageTitleClient;
    private final TransactionTemplate transactionTemplate;
    private final ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

    @Value("${trendizm.lookup.source-subforum.fetch-enabled:true}")
    private boolean fetchEnabled;

    public MemeSourceSubforumServiceImpl(MemeRepository memeRepository,
                                         WebPageTitleClient webPageTitleClient,
                                         TransactionTemplate transactionTemplate) {
        this.memeRepository = memeRepository;
        this.webPageTitleClient = webPageTitleClient;
        this.transactionTemplate = transactionTemplate;
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(MAX_QUEUE);
        executor.setThreadNamePrefix("meme-subforum-");
        executor.setRejectedExecutionHandler((task, pool) ->
                log.warn("게시판 대기열이 가득 차서 작업 하나를 버림"));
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
            log.info("게시판 채우기 memeId={} thread={}", event.memeId(), Thread.currentThread().getName());
            fillSourceSubforum(event.memeId());
        });
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void fillSourceSubforum(Long memeId) {
        try {
            Optional<Meme> meme = memeRepository.findById(memeId)
                    .filter(found -> !found.isDeleted() && found.getSourceSubforumName() == null);
            if (meme.isEmpty()) {
                return;
            }
            Optional<String> pageUrl = meme.get().getSourcePost().flatMap(SourceSubforumRules::pageUrl);
            if (pageUrl.isEmpty()) {
                return;
            }
            Optional<PageTitle> page = webPageTitleClient.fetchTitle(pageUrl.get());
            if (page.isEmpty()) {
                log.info("게시판 페이지 없음 memeId={} page={}", memeId, pageUrl.get());
                return;
            }
            Optional<SourceSubforumRules.Found> found = SourceSubforumRules.subforum(
                    page.get().finalUri(), page.get().title(), page.get().html());
            if (found.isEmpty()) {
                log.info("게시판 이름 없음 memeId={} page={}", memeId, pageUrl.get());
                return;
            }
            transactionTemplate.execute(status -> {
                memeRepository.findByIdForUpdate(memeId).filter(target -> !target.isDeleted()).ifPresent(target -> {
                    if (found.get().subforum() == null) {
                        target.changeSourceSubforum(found.get().name());
                    } else {
                        target.fillSourceSubforum(found.get().subforum(), found.get().name());
                    }
                });
                return null;
            });
        } catch (RuntimeException e) {
            log.warn("게시판 저장 실패 memeId={}", memeId, e);
        }
    }
}
