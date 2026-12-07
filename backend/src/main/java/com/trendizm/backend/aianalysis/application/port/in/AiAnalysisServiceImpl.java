package com.trendizm.backend.aianalysis.application.port.in;

import com.trendizm.backend.aianalysis.application.dto.AiAnalysisBackfillResult;
import com.trendizm.backend.aianalysis.application.dto.AiAnalysisResponse;
import com.trendizm.backend.aianalysis.application.dto.AnalysisVerdict;
import com.trendizm.backend.aianalysis.application.exception.AiAnalysisErrorCode;
import com.trendizm.backend.aianalysis.application.port.AiAnalysisService;
import com.trendizm.backend.aianalysis.application.port.out.AiAnalysisRepository;
import com.trendizm.backend.aianalysis.application.port.out.AnalysisGenerator;
import com.trendizm.backend.aianalysis.application.port.out.AnalysisQuotaStore;
import com.trendizm.backend.aianalysis.domain.entity.AiAnalysis;
import com.trendizm.backend.aianalysis.domain.enums.AiAnalysisReason;
import com.trendizm.backend.aianalysis.domain.enums.AiAnalysisStatus;
import com.trendizm.backend.chat.application.port.ChatAnswerService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.lookup.application.dto.MemeDeletedEvent;
import com.trendizm.backend.lookup.application.dto.MemeOpinionsChangedEvent;
import com.trendizm.backend.lookup.application.port.MemeTextService;
import jakarta.annotation.PreDestroy;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * AI 판단 보조(#60 4번). 밈 문서의 의견이 바뀌면 AI가 부적절한지 검토해 표시만 한다(경고·숨김은 관리자).
 * - 의견 이벤트(MemeOpinionsChangedEvent)를 커밋 뒤에 받아 검토 전용 스레드 1개에 넘긴다. 요청은 느려지지 않고, 실패해도 글 저장에는
 *   영향이 없다. 스레드가 1개라 같은 문서를 동시에 검토하지 않는다(밈 임베딩과 같은 방식). 같은 문서가 이미 대기 중이면 다시 넣지 않는다.
 * - 검토할 글은 임베딩과 같다(lookup in 포트). 글의 해시와 모델이 지난번과 같으면 AI를 다시 부르지 않는다.
 *   투표로 신뢰도 순서만 바뀌면 글이 같아 부르지 않는다.
 * - 하루 몫: 검토만 하루 dailyLimit번(기본 50)이고, 챗봇과 같은 서버 전체 하루 호출 수(chat in 포트)도 함께 쓴다.
 *   몫이 없으면 대기(PENDING)로 두고 새벽 스케줄러가 이어서 검토한다. 하루는 Gemini 한도처럼 태평양 시간으로 센다.
 * - 이 스레드에는 트랜잭션이 없어서 AI를 부르는 동안 DB 연결을 쥐지 않는다. 읽기·저장만 짧은 트랜잭션으로 한다.
 * - AI 기능이나 검토 스위치(trendizm.ai-analysis.enabled, 기본 꺼짐)가 꺼져 있으면 검토하지 않고 행도 만들지 않는다.
 * - 실행기를 Spring 빈으로 등록하지 않는다. 등록하면 기본 실행기(applicationTaskExecutor)가 만들어지지 않는다
 */
@Slf4j
@Service
@Transactional(readOnly = true)
public class AiAnalysisServiceImpl implements AiAnalysisService {

    /** 한 번에 채울 수 있는 최대 문서 수 */
    static final int MAX_BACKFILL_LIMIT = 100;

    /** 검토 전용 스레드가 기다리게 둘 수 있는 최대 작업 수 */
    static final int MAX_QUEUE = 1_000;

    /** 검토 하루 수를 세는 기준 시간대. Gemini 하루 한도(RPD)가 태평양 시간 자정에 초기화된다 */
    private static final ZoneId QUOTA_ZONE = ZoneId.of("America/Los_Angeles");

    private static final List<AiAnalysisStatus> RETRY_STATUSES = List.of(AiAnalysisStatus.PENDING, AiAnalysisStatus.FAILED);

    private final AiAnalysisRepository analysisRepository;
    private final AnalysisGenerator generator;
    private final AnalysisQuotaStore quotaStore;
    /** 다른 도메인은 in 포트로만 부른다. 호출 방향은 aianalysis → lookup, aianalysis → chat만이다 */
    private final MemeTextService memeTextService;
    private final ChatAnswerService chatAnswerService;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;
    private final int dailyLimit;

    private final ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    /** 맡겼지만 아직 끝나지 않은 작업 수(테스트가 처리가 끝나기를 기다릴 때 쓴다) */
    private final AtomicInteger pending = new AtomicInteger();
    /** 대기 중인(아직 시작하지 않은) 문서 id. 작업이 시작되면 지운다 */
    private final Set<Long> queued = ConcurrentHashMap.newKeySet();

    public AiAnalysisServiceImpl(AiAnalysisRepository analysisRepository,
                                 AnalysisGenerator generator,
                                 AnalysisQuotaStore quotaStore,
                                 MemeTextService memeTextService,
                                 ChatAnswerService chatAnswerService,
                                 TransactionTemplate transactionTemplate,
                                 Clock clock,
                                 @Value("${trendizm.ai-analysis.daily-limit:${TRENDIZM_AI_ANALYSIS_DAILY_LIMIT:50}}") int dailyLimit) {
        this.analysisRepository = analysisRepository;
        this.generator = generator;
        this.quotaStore = quotaStore;
        this.memeTextService = memeTextService;
        this.chatAnswerService = chatAnswerService;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
        this.dailyLimit = dailyLimit;
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(MAX_QUEUE);
        executor.setThreadNamePrefix("ai-analysis-");
        executor.setRejectedExecutionHandler((task, pool) -> {
            pending.decrementAndGet();
            if (task instanceof Future<?> future) {
                future.cancel(false);
            }
            log.warn("AI 검토 대기열이 가득 차서 작업 하나를 버림(대기로 남은 문서는 새벽에 다시 검토)");
        });
        // 서버를 끌 때 AI 호출을 기다리지 않는다. 남은 문서는 대기로 남아 새벽에 다시 검토한다
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }

    /** 처리 중이거나 기다리는 작업이 없는지. 테스트가 처리가 끝나기를 기다릴 때 쓴다 */
    public boolean isIdle() {
        return pending.get() == 0;
    }

    // ── 이벤트 ──

    /** 의견 이벤트는 투표마다 오므로, AI 기능이 꺼져 있으면 DB도 읽지 않고 끝낸다. 넘기기만 해서 트랜잭션이 필요 없다 */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void onOpinionsChanged(MemeOpinionsChangedEvent event) {
        if (!generator.isEnabled()) {
            return;
        }
        analyzeLater(event.memeId());
    }

    /**
     * 작성자가 문서를 지웠다. 그 문서의 검토 결과를 지운다. 남기면 "AI 확인 필요" 수에는 세지만 목록(지운 문서 제외)에는 나오지 않아
     * 관리자가 처리할 수 없다(#203 리뷰). 같은 링크로 다시 쓰여 되살아나면 의견 이벤트로 다시 검토한다.
     * AI 기능이 꺼져 있어도 지운다(켜져 있을 때 남은 결과가 있을 수 있다)
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onMemeDeleted(MemeDeletedEvent event) {
        findMeme(event.memeId()).ifPresent(analysisRepository::delete);
    }

    // ── in 포트 ──

    @Override
    public List<Long> getMemeIdsToCheck() {
        return analysisRepository.findByTargetAndFlaggedTrueAndCheckedAtIsNull(AiAnalysis.MEMES).stream()
                .map(AiAnalysis::getTargetId)
                .toList();
    }

    @Override
    public long countMemesToCheck() {
        return analysisRepository.countByTargetAndFlaggedTrueAndCheckedAtIsNull(AiAnalysis.MEMES);
    }

    @Override
    public Map<Long, AiAnalysisResponse> getMemeResults(Collection<Long> memeIds) {
        if (memeIds.isEmpty()) {
            return Map.of();
        }
        return analysisRepository.findByTargetAndTargetIdIn(AiAnalysis.MEMES, memeIds).stream()
                .collect(Collectors.toMap(AiAnalysis::getTargetId, AiAnalysisResponse::from));
    }

    @Override
    @Transactional
    public void checkMeme(Long memeId, Long adminId) {
        AiAnalysis analysis = analysisRepository.findByTargetAndTargetId(AiAnalysis.MEMES, memeId)
                .filter(AiAnalysis::isFlagged)
                .orElseThrow(() -> new BusinessException(AiAnalysisErrorCode.AI_ANALYSIS_NOT_FOUND));
        analysis.check(adminId, now());
    }

    @Override
    @Transactional
    public void checkMemeByModeration(Long memeId) {
        analysisRepository.findByTargetAndTargetId(AiAnalysis.MEMES, memeId)
                .filter(AiAnalysis::needsCheck)
                .ifPresent(analysis -> analysis.check(null, now()));
    }

    /** 대기열에 넣기만 한다. DB는 lookup in 포트가 자기 트랜잭션으로 읽는다(여기서 트랜잭션을 열면 넣는 동안 연결을 쥔다) */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public AiAnalysisBackfillResult backfillMemes(Long afterId, int limit) {
        if (!generator.isEnabled()) {
            throw new BusinessException(AiAnalysisErrorCode.AI_ANALYSIS_DISABLED);
        }
        int size = Math.clamp(limit, 1, MAX_BACKFILL_LIMIT);
        List<Long> ids = memeTextService.getVisibleMemeIds(afterId, size);
        Set<Long> analyzed = analysisRepository.findByTargetAndTargetIdIn(AiAnalysis.MEMES, ids).stream()
                .filter(analysis -> analysis.getStatus() == AiAnalysisStatus.DONE)
                .map(AiAnalysis::getTargetId)
                .collect(Collectors.toSet());
        int queuedCount = 0;
        for (Long id : ids) {
            if (!analyzed.contains(id)) {
                if (!analyzeLater(id)) {
                    throw new BusinessException(AiAnalysisErrorCode.AI_ANALYSIS_BUSY);
                }
                queuedCount++;
            }
        }
        Long next = ids.size() < size ? null : ids.getLast();
        return new AiAnalysisBackfillResult(queuedCount, next);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public int retryPending() {
        if (!generator.isEnabled()) {
            return 0;
        }
        List<AiAnalysis> waiting = analysisRepository.findByStatusInOrderByUpdatedAtAscIdAsc(
                RETRY_STATUSES, PageRequest.of(0, dailyLimit));
        int count = 0;
        for (AiAnalysis analysis : waiting) {
            if (AiAnalysis.MEMES.equals(analysis.getTarget()) && analyzeLater(analysis.getTargetId())) {
                count++;
            }
        }
        return count;
    }

    // ── 검토 ──

    /** 검토 전용 스레드에 맡긴다. 이미 대기 중이면 넣지 않고 true. 대기열이 가득 차 버려졌으면 false */
    private boolean analyzeLater(Long memeId) {
        if (!queued.add(memeId)) {
            return true;
        }
        pending.incrementAndGet();
        Future<?> task = executor.submit(() -> {
            // 시작할 때 지워야, 처리 중에 들어온 변경이 다음 작업으로 한 번 더 예약된다
            queued.remove(memeId);
            try {
                analyze(memeId);
            } catch (RuntimeException e) {
                log.warn("AI 검토 실패 memeId={}", memeId, e);
            } finally {
                pending.decrementAndGet();
            }
        });
        if (task.isCancelled()) {
            queued.remove(memeId);
            return false;
        }
        return true;
    }

    /**
     * 문서 하나를 검토한다(검토 전용 스레드에서만). 글이 없으면(숨김·삭제) 건너뛴다. 결과를 저장할 행을 먼저 만들거나
     * 고쳐 두고(대기), 하루 몫이 있을 때만 AI를 부른다. 몫이 없거나 한도 초과면 대기로 남겨 새벽에 다시 한다
     */
    private void analyze(Long memeId) {
        Optional<String> text = memeTextService.getText(memeId);
        if (text.isEmpty()) {
            // 숨기거나 지운 문서. 결과가 없는 대기·실패 행은 지운다. 남기면 다시 하기(오래된 순 하루 몫만큼)의 앞자리를 계속 차지해
            // 진짜 대기 문서가 검토되지 않는다(#203 리뷰). 숨김을 풀거나 되살린 뒤 의견이 바뀌면 다시 만들어진다
            transactionTemplate.executeWithoutResult(status -> findMeme(memeId)
                    .filter(analysis -> analysis.getStatus() != AiAnalysisStatus.DONE)
                    .ifPresent(analysisRepository::delete));
            return;
        }
        String hash = sha256(text.get());
        String model = generator.model();
        boolean analyzed = Boolean.TRUE.equals(transactionTemplate.execute(status ->
                markPending(memeId, hash, model)));
        if (analyzed || !reserveCall()) {
            return;
        }
        AnalysisVerdict verdict;
        try {
            verdict = generator.analyze(text.get());
        } catch (BusinessException e) {
            if (e.getErrorCode() != AiAnalysisErrorCode.AI_ANALYSIS_RATE_LIMITED) {
                transactionTemplate.executeWithoutResult(status -> findMeme(memeId).ifPresent(AiAnalysis::fail));
            }
            log.warn("AI 검토 호출 실패 memeId={} code={}", memeId, e.getErrorCode().code());
            return;
        }
        transactionTemplate.executeWithoutResult(status -> findMeme(memeId)
                // 그사이 글이 또 바뀌었으면 이 결과는 옛 글의 것이라 저장하지 않는다(바뀐 글은 다음 작업이 검토한다)
                .filter(analysis -> hash.equals(analysis.getContentHash()))
                .ifPresent(analysis -> analysis.complete(verdict.flagged(),
                        AiAnalysisReason.fromSlug(verdict.reason()).orElse(null), verdict.explanation(),
                        verdict.safety(), model, now())));
    }

    /** 행을 만들거나 글이 바뀌었으면 대기로 돌린다. 지금 글·모델로 이미 검토했으면 true(다시 부르지 않는다) */
    private boolean markPending(Long memeId, String hash, String model) {
        Optional<AiAnalysis> found = findMeme(memeId);
        if (found.isEmpty()) {
            analysisRepository.save(AiAnalysis.create(AiAnalysis.MEMES, memeId, hash));
            return false;
        }
        AiAnalysis analysis = found.get();
        if (analysis.isAnalyzed(hash, model)) {
            return true;
        }
        analysis.requestAgain(hash);
        return false;
    }

    /**
     * 검토 하루 몫과 서버 전체 하루 호출 수를 하나씩 쓴다. 서버 전체를 다 썼으면 검토 몫을 돌려준다.
     * Redis에 문제가 있으면 부르지 않는다(대기로 남아 나중에 다시 한다)
     */
    private boolean reserveCall() {
        LocalDate day = LocalDate.ofInstant(clock.instant(), QUOTA_ZONE);
        try {
            if (!quotaStore.use(day, dailyLimit)) {
                return false;
            }
            if (!chatAnswerService.reserveServiceCalls(1)) {
                quotaStore.refund(day);
                return false;
            }
            return true;
        } catch (RuntimeException e) {
            log.warn("AI 검토 하루 몫 확인 실패: {}", e.getMessage());
            return false;
        }
    }

    private Optional<AiAnalysis> findMeme(Long memeId) {
        return analysisRepository.findByTargetAndTargetId(AiAnalysis.MEMES, memeId);
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault());
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
