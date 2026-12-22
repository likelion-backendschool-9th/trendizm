package com.trendizm.backend.chat.application.port.in;

import com.trendizm.backend.chat.application.dto.ChatAnswerResponse;
import com.trendizm.backend.chat.application.dto.ChatAnswerSourceResponse;
import com.trendizm.backend.chat.application.dto.ChatMessageCancelResponse;
import com.trendizm.backend.chat.application.dto.ChatQuotaResponse;
import com.trendizm.backend.chat.application.dto.command.AskQuestionCommand;
import com.trendizm.backend.chat.application.exception.ChatErrorCode;
import com.trendizm.backend.chat.application.port.ChatAnswerListener;
import com.trendizm.backend.chat.application.port.ChatAnswerService;
import com.trendizm.backend.chat.application.port.out.ChatConversationRepository;
import com.trendizm.backend.chat.application.port.out.ChatMessageRepository;
import com.trendizm.backend.chat.application.port.out.ChatMessageSourceRepository;
import com.trendizm.backend.chat.application.port.out.external.AnswerGenerator;
import com.trendizm.backend.chat.application.port.out.external.ChatCancelStore;
import com.trendizm.backend.chat.application.port.out.external.ChatQuotaStore;
import com.trendizm.backend.chat.application.port.out.external.ChatTurn;
import com.trendizm.backend.chat.domain.entity.ChatConversation;
import com.trendizm.backend.chat.domain.entity.ChatMessage;
import com.trendizm.backend.chat.domain.entity.ChatMessageSource;
import com.trendizm.backend.chat.domain.enums.ChatRole;
import com.trendizm.backend.embedding.application.dto.EmbeddingMatchResponse;
import com.trendizm.backend.embedding.application.port.EmbeddingService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.lookup.application.dto.MemeSourceResponse;
import com.trendizm.backend.lookup.application.port.MemeSourceService;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 질문 하나의 흐름: 하루 제한·동시 질문 확인 → (이어지는 질문이면) 질문 다시 쓰기 → 임베딩 검색 → 공개 문서 확인 → 답변 스트리밍(쓴 문서 먼저) → 저장.
 * - 답변은 전용 스레드에서 만든다. 요청 스레드는 바로 돌아가고, 만드는 동안 DB 연결을 쥐지 않는다(조회와 저장 때만 잠깐 빌린다).
 * - 질문과 답변은 끝까지 만들었을 때만 함께 저장한다. 실패하거나 중간에 끊기면 아무것도 남지 않는다(새 대화면 대화도 안 생긴다).
 * - 하루 질문 수는 시작할 때 쓰고, 우리 쪽이나 AI 오류로 답하지 못했을 때만 돌려준다.
 *   회원이 중간에 끊거나 정지했거나, 답변이 안전 정책으로 막혔거나, 만드는 중에 대화를 지운 경우는 이미 AI를 불렀으므로 돌려주지 않는다.
 * - 회원별 수와 함께 서버 전체 하루 답변 모델(Flash Lite) 호출 수(globalDailyLimit)도 쓴다. 계정을 여러 개 만들어도 Gemini 하루 한도를
 *   넘지 않게 하기 위해서다. 질문 단위로 세면 이어지는 질문(다시 쓰기 + 답변, 2번)만 하는 계정이 많을 때 실제 호출이 상한의 2배까지 갈 수 있다.
 *   시작할 때 새 질문은 1번, 이어지는 질문은 2번을 미리 쓰고, 끝날 때 실제로 부르지 않은 만큼 돌려준다. 그래서 임베딩·DB 오류나
 *   답변 전 정지처럼 Flash Lite를 부르기 전에 끝나면 전체 수가 줄지 않는다. 부르다 실패한 호출은 Gemini 한도를 썼을 수 있어 돌려주지 않는다.
 *   Gemini 한도는 태평양 시간 자정에 초기화되므로 이 수도 태평양 날짜로 센다.
 * - 실행기를 Spring 빈으로 등록하지 않는다. 등록하면 Boot가 기본 실행기를 만들지 않아 다른 비동기 기능까지 이 실행기를 쓰게 된다.
 */
@Slf4j
@Service
@Transactional(readOnly = true)
public class ChatAnswerServiceImpl implements ChatAnswerService {

    /** 프롬프트에 넣는 최근 메시지 수(질문 3개 + 답변 3개). 대화가 길어져도 비용이 늘지 않는다 */
    static final int HISTORY_SIZE = 6;

    /** 서버 전체에서 동시에 만드는 답변 수. 넘으면 기다리게 하지 않고 CHAT_BUSY로 바로 알린다 */
    public static final int MAX_CONCURRENT_ANSWERS = 20;

    /** 답변 하나에 걸릴 수 있는 가장 긴 시간(다시 쓰기 15초 + 임베딩 20초 + 답변 60초)보다 길게 잡는다 */
    static final Duration LOCK_TTL = Duration.ofMinutes(3);

    /** 서버 전체 호출 수에서 새 질문(답변)과 이어지는 질문(다시 쓰기 + 답변)이 미리 쓰는 Flash Lite 호출 수 */
    static final int NEW_QUESTION_CALLS = 1;
    static final int FOLLOW_UP_CALLS = 2;

    /** 회원별 하루 질문 수를 세는 기준 시간대. 화면에 "자정에 다시 채워진다"고 안내한다 */
    private static final ZoneId QUOTA_ZONE = ZoneId.of("Asia/Seoul");

    /** 서버 전체 하루 호출 수를 세는 기준 시간대. Gemini 하루 한도(RPD)가 태평양 시간 자정에 초기화된다 */
    private static final ZoneId GLOBAL_QUOTA_ZONE = ZoneId.of("America/Los_Angeles");

    private final ChatConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final ChatMessageSourceRepository sourceRepository;
    private final ChatQuotaStore quotaStore;
    private final ChatCancelStore cancelStore;
    private final AnswerGenerator answerGenerator;
    /** 다른 도메인은 in 포트로만 부른다. 호출 방향은 chat → embedding, chat → lookup만이다 */
    private final EmbeddingService embeddingService;
    private final MemeSourceService memeSourceService;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;
    private final int dailyLimit;
    /**
     * 서버 전체 하루 답변 모델(Flash Lite) 호출 수. 질문 수가 아니라 호출 수다(새 질문 1번, 이어지는 질문 2번).
     * 2026-12-05 무료 등급 Gemini 3.5 Flash Lite 하루 500번에 여유 0.8을 곱해 400으로 정했다. 질문 임베딩은 다른 모델이라
     * 한도(무료 하루 1,000번)를 따로 쓰고 여기서 세지 않는다. 유료 등급으로 바꾸면 비용에 맞춰 설정값만 바꾼다
     */
    private final int globalDailyLimit;
    private final int topK;
    /**
     * 근거로 쓰는 최소 유사도. 2026-12-21 평가 세트 169개(정답 있음 137, 정답 없음 32)로 재어 0.65 → 0.70으로 올렸다.
     * 근거 Precision 27.1% → 72.5%, 오탐 53.1% → 15.6%, 정답 적중 100% → 95.6%. 측정 근거는 이슈 #325.
     */
    private final double minSimilarity;
    private final ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

    public ChatAnswerServiceImpl(ChatConversationRepository conversationRepository,
                                 ChatMessageRepository messageRepository,
                                 ChatMessageSourceRepository sourceRepository,
                                 ChatQuotaStore quotaStore,
                                 ChatCancelStore cancelStore,
                                 AnswerGenerator answerGenerator,
                                 EmbeddingService embeddingService,
                                 MemeSourceService memeSourceService,
                                 TransactionTemplate transactionTemplate,
                                 Clock clock,
                                 @Value("${trendizm.chat.daily-limit:30}") int dailyLimit,
                                 @Value("${trendizm.chat.global-daily-limit:400}") int globalDailyLimit,
                                 @Value("${trendizm.chat.top-k:5}") int topK,
                                 @Value("${trendizm.chat.min-similarity:0.70}") double minSimilarity) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.sourceRepository = sourceRepository;
        this.quotaStore = quotaStore;
        this.cancelStore = cancelStore;
        this.answerGenerator = answerGenerator;
        this.embeddingService = embeddingService;
        this.memeSourceService = memeSourceService;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
        this.dailyLimit = dailyLimit;
        this.globalDailyLimit = globalDailyLimit;
        this.topK = topK;
        this.minSimilarity = minSimilarity;
        executor.setCorePoolSize(MAX_CONCURRENT_ANSWERS);
        executor.setMaxPoolSize(MAX_CONCURRENT_ANSWERS);
        executor.setAllowCoreThreadTimeOut(true);
        executor.setQueueCapacity(0);
        executor.setThreadNamePrefix("chat-answer-");
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
    }

    /**
     * 서버가 꺼지기 시작하면 만드는 중인 답변을 먼저 끊는다. 열린 응답이 있으면 Spring이 30초까지 기다리는데
     * Docker는 10초 뒤 강제로 끈다. ContextClosedEvent는 웹 서버가 요청을 기다리기 전에 발행된다
     */
    @EventListener(ContextClosedEvent.class)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void shutdown() {
        executor.shutdown();
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void ask(AskQuestionCommand command, ChatAnswerListener listener) {
        Long userId = command.userId();
        if (!embeddingService.isEnabled()) {
            throw new BusinessException(ChatErrorCode.CHAT_DISABLED);
        }
        if (command.conversationId() != null
                && conversationRepository.findByIdAndUserId(command.conversationId(), userId).isEmpty()) {
            throw new BusinessException(ChatErrorCode.CHAT_CONVERSATION_NOT_FOUND);
        }
        // 정지가 질문보다 먼저 왔으면(보내자마자 정지, 다시 보내는 순간 정지) 질문 수를 쓰거나 AI를 부르기 전에 멈춘다
        checkNotCanceled(command, () -> cancelStore.isCanceled(userId, command.requestId()));
        String lock = UUID.randomUUID().toString();
        if (!quotaStore.acquire(userId, lock, LOCK_TTL)) {
            throw new BusinessException(ChatErrorCode.CHAT_ANSWER_IN_PROGRESS);
        }
        // 자정을 넘겨 끝나도 쓴 날짜에 돌려주도록 시작한 날짜를 들고 간다
        LocalDate day = today();
        LocalDate globalDay = LocalDate.ofInstant(clock.instant(), GLOBAL_QUOTA_ZONE);
        // 이어지는 질문은 다시 쓰기와 답변으로 Flash Lite를 두 번 부를 수 있다. 부르지 않은 만큼은 끝날 때 돌려준다
        int globalCalls = command.conversationId() == null ? NEW_QUESTION_CALLS : FOLLOW_UP_CALLS;
        boolean used = false;
        boolean globalUsed = false;
        boolean started = false;
        try {
            used = quotaStore.use(userId, day, dailyLimit);
            if (!used) {
                throw new BusinessException(ChatErrorCode.CHAT_DAILY_LIMIT_EXCEEDED);
            }
            globalUsed = quotaStore.useGlobal(globalDay, globalDailyLimit, globalCalls);
            if (!globalUsed) {
                throw new BusinessException(ChatErrorCode.CHAT_SERVICE_LIMIT_EXCEEDED);
            }
            executor.execute(() -> answer(command, listener, lock, day, globalDay, globalCalls));
            started = true;
        } catch (TaskRejectedException e) {
            throw new BusinessException(ChatErrorCode.CHAT_BUSY);
        } finally {
            // 시작하지 못했으면 AI를 부르지 않았으므로 회원별·전체 수를 모두 돌려준다
            if (!started) {
                cleanUp(userId, lock, used ? day : null, globalDay, globalUsed ? globalCalls : 0);
            }
        }
    }

    /** Redis에 기록만 한다. 답변을 만드는 스레드가 저장하기 직전에 확인한다. 답변이 가장 오래 걸려도 남아 있게 LOCK_TTL 동안 둔다 */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ChatMessageCancelResponse cancel(Long userId, String requestId) {
        return new ChatMessageCancelResponse(cancelStore.cancel(userId, requestId, LOCK_TTL));
    }

    /** Redis만 읽는다. 한도를 낮춰 이미 더 썼으면 0으로 준다 */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ChatQuotaResponse getQuota(Long userId) {
        return new ChatQuotaResponse(embeddingService.isEnabled(), dailyLimit,
                Math.max(0, dailyLimit - quotaStore.used(userId, today())));
    }

    /** Redis만 쓴다. 날짜는 챗봇과 같이 태평양 시간이다(Gemini 하루 한도가 그때 초기화된다) */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public boolean reserveServiceCalls(int calls) {
        return quotaStore.useGlobal(globalToday(), globalDailyLimit, calls);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void refundServiceCalls(int calls) {
        quotaStore.refundGlobal(globalToday(), calls);
    }

    private LocalDate globalToday() {
        return LocalDate.ofInstant(clock.instant(), GLOBAL_QUOTA_ZONE);
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), QUOTA_ZONE);
    }

    /** 전용 스레드에서 돈다. 잠금을 먼저 푼 뒤 결과를 알려서, 화면이 답변을 다 받고 바로 다음 질문을 해도 막히지 않게 한다 */
    private void answer(AskQuestionCommand command, ChatAnswerListener listener, String lock, LocalDate day,
                        LocalDate globalDay, int globalCalls) {
        ChatAnswerResponse result = null;
        ErrorCode error = null;
        boolean refund = false;
        AtomicInteger aiCalls = new AtomicInteger();
        try {
            result = generate(command, listener, aiCalls);
        } catch (BusinessException e) {
            error = chatError(e.getErrorCode());
            refund = error != ChatErrorCode.CHAT_ANSWER_BLOCKED && error != ChatErrorCode.CHAT_CONVERSATION_NOT_FOUND
                    && error != ChatErrorCode.CHAT_ANSWER_CANCELED;
        } catch (RuntimeException e) {
            log.error("챗봇 답변 실패 userId={}", command.userId(), e);
            error = ChatErrorCode.CHAT_ANSWER_FAILED;
            refund = true;
        }
        // 서버를 끄며 끊은 스레드면 중단 표시가 남아 있어 Redis 정리가 실패한다. 표시를 지우고 정리한다
        Thread.interrupted();
        // 서버 전체 수는 성공·실패와 상관없이 실제로 부르지 않은 Flash Lite 호출만큼 돌려준다
        cleanUp(command.userId(), lock, refund ? day : null, globalDay, Math.max(0, globalCalls - aiCalls.get()));
        if (error != null) {
            listener.onError(error);
        } else if (result != null) {
            listener.onDone(result);
        }
    }

    /**
     * 질문 임베딩처럼 다른 도메인이 던진 오류를 챗봇 오류로 바꾼다. 화면은 CHAT_* 코드만 알면 된다.
     * 다른 도메인의 에러 코드는 참조할 수 없어서 상태 코드로 나눈다
     */
    private static ErrorCode chatError(ErrorCode errorCode) {
        if (errorCode instanceof ChatErrorCode) {
            return errorCode;
        }
        return errorCode.status() == HttpStatus.TOO_MANY_REQUESTS
                ? ChatErrorCode.CHAT_RATE_LIMITED : ChatErrorCode.CHAT_ANSWER_FAILED;
    }

    /** 저장까지 끝나면 결과를, 받는 쪽이 끊어서 멈췄으면 null. aiCalls에는 Flash Lite를 부르기 직전마다 1을 더한다 */
    private ChatAnswerResponse generate(AskQuestionCommand command, ChatAnswerListener listener, AtomicInteger aiCalls) {
        List<ChatTurn> history = history(command.conversationId());
        String searchQuestion = command.question();
        if (!history.isEmpty()) {
            aiCalls.incrementAndGet();
            searchQuestion = answerGenerator.rewriteQuestion(history, command.question());
        }

        List<EmbeddingMatchResponse> matches = embeddingService.search(MemeSourceResponse.TARGET, searchQuestion, topK).stream()
                .filter(match -> match.similarity() >= minSimilarity)
                .toList();
        Map<Long, Double> similarities = matches.stream()
                .collect(Collectors.toMap(EmbeddingMatchResponse::targetId, EmbeddingMatchResponse::similarity));
        List<MemeSourceResponse> memes = memeSourceService.getSources(matches.stream().map(EmbeddingMatchResponse::targetId).toList());

        // 질문을 다시 쓰거나 문서를 찾는 동안에는 화면이 끊은 것을 알 수 없다. 이미 정지했으면 답변을 만들지 않는다
        checkNotCanceled(command, () -> cancelStore.isCanceled(command.userId(), command.requestId()));

        // 유사도 기준을 넘었어도 질문과 상관없는 문서일 수 있다. 답변에 실제로 쓴 문서만 근거로 보내고 저장한다
        List<ChatAnswerSourceResponse> sources = new ArrayList<>();
        StringBuilder answer = new StringBuilder();
        aiCalls.incrementAndGet();
        boolean finished = answerGenerator.streamAnswer(history, command.question(), memes, used -> {
            used.forEach(meme -> sources.add(ChatAnswerSourceResponse.of(meme, similarities.get(meme.id()))));
            listener.onSources(List.copyOf(sources));
        }, part -> {
            // PostgreSQL은 NULL 문자를 저장하지 못한다(H2 테스트에서는 드러나지 않는다)
            String text = part.replace("\u0000", "");
            answer.append(text);
            return listener.onDelta(text);
        });
        if (!finished) {
            return null;
        }
        if (answer.toString().isBlank()) {
            throw new BusinessException(ChatErrorCode.CHAT_ANSWER_FAILED);
        }
        checkNotCanceled(command, () -> !cancelStore.startSaving(command.userId(), command.requestId(), LOCK_TTL));
        return transactionTemplate.execute(status -> save(command, answer.toString().strip(), sources));
    }

    /** 정지했으면 CHAT_ANSWER_CANCELED. Redis를 쓸 수 없으면 정지도 기록되지 못했을 것이라, 만들던 답변을 버리지 않고 계속한다 */
    private static void checkNotCanceled(AskQuestionCommand command, BooleanSupplier canceled) {
        if (command.requestId() == null) {
            return;
        }
        boolean stop = false;
        try {
            stop = canceled.getAsBoolean();
        } catch (RuntimeException e) {
            log.warn("챗봇 답변 정지 확인 실패 userId={}", command.userId(), e);
        }
        if (stop) {
            throw new BusinessException(ChatErrorCode.CHAT_ANSWER_CANCELED);
        }
    }

    private List<ChatTurn> history(Long conversationId) {
        if (conversationId == null) {
            return List.of();
        }
        return messageRepository.findByConversationIdAndIdLessThanOrderByIdDesc(
                        conversationId, Long.MAX_VALUE, PageRequest.of(0, HISTORY_SIZE))
                .reversed().stream()
                .map(message -> new ChatTurn(message.getRole().slug(), message.getContent()))
                .toList();
    }

    /**
     * 이어지는 대화는 먼저 마지막 메시지 시각을 바꿔 본다. 만드는 동안 대화가 지워졌으면 0행이라 저장하지 않고 끝낸다
     * (대화 없는 메시지가 남지 않게). 1행이면 그 행이 잠겨서, 뒤이은 삭제는 여기서 저장한 메시지까지 함께 지운다
     */
    private ChatAnswerResponse save(AskQuestionCommand command, String answer, List<ChatAnswerSourceResponse> sources) {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault());
        ChatConversation conversation;
        if (command.conversationId() == null) {
            conversation = conversationRepository.save(
                    ChatConversation.create(command.userId(), command.question(), now));
        } else {
            if (conversationRepository.touch(command.conversationId(), command.userId(), now) == 0) {
                throw new BusinessException(ChatErrorCode.CHAT_CONVERSATION_NOT_FOUND);
            }
            conversation = conversationRepository.findByIdAndUserId(command.conversationId(), command.userId())
                    .orElseThrow(() -> new BusinessException(ChatErrorCode.CHAT_CONVERSATION_NOT_FOUND));
        }
        boolean grounded = !sources.isEmpty();
        ChatMessage question = messageRepository.save(
                ChatMessage.create(conversation.getId(), ChatRole.USER, command.question(), false));
        ChatMessage saved = messageRepository.save(
                ChatMessage.create(conversation.getId(), ChatRole.ASSISTANT, answer, grounded));
        sources.forEach(source -> sourceRepository.save(
                ChatMessageSource.create(saved.getId(), source.target(), source.targetId(), source.similarity())));
        return new ChatAnswerResponse(conversation.getId(), conversation.getTitle(), question.getId(), saved.getId(), grounded);
    }

    /** 정리가 실패해도 원래 결과를 가리지 않는다. 잠금은 LOCK_TTL 뒤에 저절로 풀린다 */
    private void cleanUp(Long userId, String lock, LocalDate refundDay, LocalDate globalDay, int globalRefund) {
        try {
            if (refundDay != null) {
                quotaStore.refund(userId, refundDay);
            }
            if (globalRefund > 0) {
                quotaStore.refundGlobal(globalDay, globalRefund);
            }
            quotaStore.release(userId, lock);
        } catch (RuntimeException e) {
            log.warn("챗봇 질문 수·잠금 정리 실패 userId={}", userId, e);
        }
    }
}
