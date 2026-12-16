package com.trendizm.backend.lookup.application.port.in;

import com.trendizm.backend.embedding.application.dto.command.SaveEmbeddingCommand;
import com.trendizm.backend.embedding.application.port.EmbeddingService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.lookup.application.dto.AdminLookupEmbeddingsBackfillResponse;
import com.trendizm.backend.lookup.application.event.MemeOpinionsChangedEvent;
import com.trendizm.backend.lookup.application.event.MemeTitleChangedEvent;
import com.trendizm.backend.lookup.application.event.MemeVisibilityChangedEvent;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeEmbeddingService;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import jakarta.annotation.PreDestroy;
import java.util.List;
import java.util.Comparator;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 밈 문서 임베딩. 호출 방향은 lookup → embedding만이다.
 * - 이벤트는 문서·의견 저장이 커밋된 뒤에(AFTER_COMMIT) 받아 임베딩 전용 스레드 1개에 넘긴다. Gemini 호출이 요청을 느리게 하지 않고,
 *   실패해도 글 저장에는 영향이 없다(로그만 남긴다). 실패한 문서는 관리자 채우기(backfill)로 다시 맞춘다.
 * - 스레드가 1개라 같은 문서의 작업이 동시에 돌지 않는다. 여러 스레드면 "읽기 → Gemini 호출 → 저장" 사이에 다른 작업이 끼어들어
 *   예전 내용이 나중에 저장되거나, 숨김으로 지운 임베딩을 먼저 시작한 작업이 다시 만들 수 있다.
 *   작업은 실행할 때 DB를 읽으므로 마지막 작업이 최신 상태를 저장한다.
 * - 관리자 채우기(backfill)도 문서마다 이 스레드에 맡기고 끝나기를 기다린다. 요청 스레드에서 바로 처리하면 이벤트와 겹쳐,
 *   숨김으로 지운 임베딩을 채우기가 다시 만들 수 있다(채우기는 공개 문서만 다루므로 다시 돌려도 지워지지 않는다).
 * - 같은 문서의 이벤트 작업이 이미 대기 중이면 새로 넣지 않는다. 작업은 실행할 때 DB를 읽으므로 하나만 있어도 결과가 같고,
 *   투표가 몰린 문서 하나가 대기열을 채워 다른 문서의 작업이 버려지는 것을 막는다.
 * - 대기열이 차면(MAX_QUEUE) 그 작업은 버리고(취소) 로그만 남긴다. 이벤트 작업은 채우기로 다시 맞추고, 채우기는 MEME_EMBEDDING_BUSY로 끝난다.
 * - 실행기를 Spring 빈(Executor)으로 등록하지 않는다. 등록하면 Spring Boot가 기본 실행기(applicationTaskExecutor)를
 *   만들지 않아 다른 비동기 기능까지 이 스레드 하나를 쓰게 된다.
 * - AI 기능이 꺼져 있으면(EmbeddingService.isEnabled) 저장하지 않는다. 숨김·삭제된 문서의 임베딩은 꺼져 있어도 지운다.
 */
@Slf4j
@Service
@Transactional(readOnly = true)
public class MemeEmbeddingServiceImpl implements MemeEmbeddingService {

    /** 임베딩 텍스트에 넣을 신뢰도 상위 공개 의견 수 */
    static final int TOP_OPINIONS = 3;

    /** 한 번에 채울 수 있는 최대 문서 수. Gemini를 문서마다 부르므로 요청 하나가 너무 길어지지 않게 막는다 */
    static final int MAX_BACKFILL_LIMIT = 100;

    /** 임베딩 전용 스레드가 기다리게 둘 수 있는 최대 작업 수 */
    static final int MAX_QUEUE = 1_000;

    private final MemeRepository memeRepository;
    private final MemeInterpretationRepository interpretationRepository;
    /** 다른 도메인(embedding)은 in 포트로만 부른다 */
    private final EmbeddingService embeddingService;
    private final ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    /** 맡겼지만 아직 끝나지 않은 작업 수. 실행기의 작업 수는 대기열에서 꺼낸 직후 잠깐 0으로 보여서 따로 센다 */
    private final AtomicInteger pending = new AtomicInteger();
    /** 대기 중인(아직 시작하지 않은) 이벤트 작업의 문서 id. 작업이 시작되면 지운다 */
    private final Set<Long> queued = ConcurrentHashMap.newKeySet();

    public MemeEmbeddingServiceImpl(MemeRepository memeRepository,
                                    MemeInterpretationRepository interpretationRepository,
                                    EmbeddingService embeddingService) {
        this.memeRepository = memeRepository;
        this.interpretationRepository = interpretationRepository;
        this.embeddingService = embeddingService;
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(MAX_QUEUE);
        executor.setThreadNamePrefix("meme-embedding-");
        executor.setRejectedExecutionHandler((task, pool) -> {
            pending.decrementAndGet();
            // 취소해야 기다리던 채우기 요청이 멈추지 않고 MEME_EMBEDDING_BUSY로 끝난다
            if (task instanceof Future<?> future) {
                future.cancel(false);
            }
            log.warn("밈 임베딩 대기열이 가득 차서 작업 하나를 버림");
        });
        // 서버를 끌 때 Gemini 호출을 기다리지 않는다. 남은 작업은 취소되고(채우기는 MEME_EMBEDDING_BUSY), 채우기로 다시 맞춘다
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
    }

    /*
     * 리스너는 작업을 넘기기만 해서 트랜잭션이 필요 없다. 클래스의 readOnly 트랜잭션이 붙으면
     * Spring이 @TransactionalEventListener에 허용하지 않으므로 NOT_SUPPORTED로 덮는다.
     */

    /** 의견 이벤트는 투표마다 오므로, AI 기능이 꺼져 있으면 DB도 읽지 않고 끝낸다 */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void onOpinionsChanged(MemeOpinionsChangedEvent event) {
        if (!embeddingService.isEnabled()) {
            return;
        }
        refreshLater(event.memeId());
    }

    /** 관리자가 출처 제목을 바꿨다. 제목이 임베딩 텍스트에 들어가므로 다시 만든다. AI 기능이 꺼져 있으면 끝낸다 */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void onTitleChanged(MemeTitleChangedEvent event) {
        if (!embeddingService.isEnabled()) {
            return;
        }
        refreshLater(event.memeId());
    }

    /** 숨김 이벤트는 AI 기능이 꺼져 있어도 처리한다. 숨긴 문서의 임베딩을 지워야 한다 */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void onVisibilityChanged(MemeVisibilityChangedEvent event) {
        refreshLater(event.memeId());
    }

    /** 처리 중이거나 기다리는 작업이 없는지. 테스트가 이벤트 처리가 끝나기를 기다릴 때 쓴다 */
    public boolean isIdle() {
        return pending.get() == 0;
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }

    /** 다른 스레드라 호출한 쪽에 오류가 전달되지 않는다. 임베딩은 없어도 글은 정상이므로 기록만 한다 */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void refreshLater(Long memeId) {
        if (!queued.add(memeId)) {
            return;
        }
        Future<?> task = submit(() -> {
            // 시작할 때 지워야, 처리 중에 들어온 변경이 다음 작업으로 한 번 더 예약된다
            queued.remove(memeId);
            try {
                refresh(memeId);
            } catch (RuntimeException e) {
                log.warn("밈 임베딩 저장 실패 memeId={}", memeId, e);
            }
        });
        if (task.isCancelled()) {
            queued.remove(memeId);
        }
    }

    /** 채우기용. 전용 스레드에서 refresh하고 끝날 때까지 기다린다. refresh의 오류는 그대로 던진다 */
    private void refreshAndWait(Long memeId) {
        Future<?> task = submit(() -> refresh(memeId));
        try {
            task.get();
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            throw new IllegalStateException("밈 임베딩 저장 실패 memeId=" + memeId, e.getCause());
        } catch (CancellationException e) {
            throw new BusinessException(MemeErrorCode.MEME_EMBEDDING_BUSY);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(MemeErrorCode.MEME_EMBEDDING_BUSY);
        }
    }

    private Future<?> submit(Runnable work) {
        pending.incrementAndGet();
        return executor.submit(() -> {
            try {
                work.run();
            } finally {
                pending.decrementAndGet();
            }
        });
    }

    /**
     * 문서의 임베딩을 지금 상태로 맞춘다. 공개·경고 문서면 저장(텍스트가 그대로면 Gemini를 부르지 않음), 숨겼거나 없으면 지운다.
     * 임베딩 전용 스레드에서만 부른다(refreshLater, refreshAndWait). 다른 곳에서 바로 부르면 같은 문서를 동시에 다루게 되므로
     * 포트에 두지 않고 private으로 막는다. 이 스레드에는 트랜잭션이 없어서 Gemini를 부르는 동안 DB 연결을 쥐지 않는다.
     * 삭제·저장은 EmbeddingService가 각자 짧은 트랜잭션으로 한다
     */
    private void refresh(Long memeId) {
        Optional<Meme> meme = memeRepository.findById(memeId).filter(found -> !found.isHidden());
        if (meme.isEmpty()) {
            embeddingService.delete(Meme.TABLE_NAME, memeId);
            return;
        }
        if (!embeddingService.isEnabled()) {
            return;
        }
        List<MemeInterpretation> opinions = interpretationRepository
                .findTopByMemeIdOrderByTrust(memeId, PageRequest.of(0, TOP_OPINIONS));
        embeddingService.save(new SaveEmbeddingCommand(Meme.TABLE_NAME, memeId, embeddingText(meme.get(), opinions)));
    }

    /**
     * 한 번에 최대 limit개만 하고 다음 시작점을 돌려준다. 텍스트가 그대로인 문서는 Gemini를 부르지 않아 다시 돌려도 비용이 거의 없다.
     * 트랜잭션을 열지 않는다(NOT_SUPPORTED). 열면 문서 limit개의 Gemini 호출이 끝날 때까지 DB 연결 하나를 쥐고 있게 된다
     * (EmbeddingService.save가 바깥 트랜잭션을 멈춰도 멈춘 트랜잭션의 연결은 반납되지 않는다)
     */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public AdminLookupEmbeddingsBackfillResponse backfill(Long afterId, int limit) {
        if (!embeddingService.isEnabled()) {
            throw new BusinessException(MemeErrorCode.MEME_EMBEDDING_DISABLED);
        }
        int size = Math.clamp(limit, 1, MAX_BACKFILL_LIMIT);
        List<Meme> memes = memeRepository.findByIdGreaterThanAndStatusInOrderByIdAsc(
                afterId == null ? 0L : afterId, Meme.VISIBLE_STATUSES, PageRequest.of(0, size));
        for (Meme meme : memes) {
            refreshAndWait(meme.getId());
        }
        Long next = memes.size() < size ? null : memes.getLast().getId();
        return new AdminLookupEmbeddingsBackfillResponse(memes.size(), next);
    }

    /**
     * 의견은 신뢰도 상위 3개를 고른 뒤 id 순으로 적는다. 신뢰도 순으로 적으면 투표로 순위만 바뀌어도 글이 달라져
     * Gemini를 다시 부르게 된다. id 순이면 상위 3개가 바뀌거나 내용이 고쳐졌을 때만 부른다.
     * 예문이 있을 때만 그 의견 줄 다음에 "예문: "을 붙인다. 예문이 없으면 아래 글과 한 글자도 다르지 않다.
     * 예:
     * 단어: 럭키비키
     * 제목: 원영적 사고 모음
     * 의견:
     * - 긍정적으로 생각하기: 안 좋은 일도 좋게 보는 말
     * - 운이 좋다: 럭키에서 왔다
     *   예문: 오늘 럭키비키하다
     */
    static String embeddingText(Meme meme, List<MemeInterpretation> opinions) {
        StringBuilder text = new StringBuilder("단어: ").append(meme.getWord());
        if (meme.getTitle() != null && !meme.getTitle().isBlank()) {
            text.append("\n제목: ").append(meme.getTitle().strip());
        }
        if (!opinions.isEmpty()) {
            text.append("\n의견:");
            for (MemeInterpretation opinion : opinions.stream().sorted(Comparator.comparing(MemeInterpretation::getId)).toList()) {
                text.append("\n- ").append(opinion.getMeaning().strip());
                if (opinion.getContent() != null && !opinion.getContent().isBlank()) {
                    text.append(": ").append(opinion.getContent().strip());
                }
                for (String example : opinion.exampleLines()) {
                    text.append("\n  예문: ").append(example);
                }
            }
        }
        return text.toString();
    }
}
