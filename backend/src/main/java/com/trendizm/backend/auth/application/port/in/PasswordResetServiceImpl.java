package com.trendizm.backend.auth.application.port.in;

import com.trendizm.backend.auth.application.exception.AuthErrorCode;
import com.trendizm.backend.auth.application.port.PasswordResetService;
import com.trendizm.backend.auth.application.port.out.external.EmailVerificationStore;
import com.trendizm.backend.auth.application.port.out.external.PasswordResetEntry;
import com.trendizm.backend.auth.application.port.out.external.PasswordResetStore;
import com.trendizm.backend.auth.application.port.out.external.VerificationMailSender;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.member.application.dto.MemberCredentialsResponse;
import com.trendizm.backend.member.application.port.MemberService;
import jakarta.annotation.PreDestroy;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 비밀번호 찾기. 링크 방식(와이어프레임 forgot-password)이다.
 * - 토큰은 임의의 32바이트이고 Redis에는 SHA-256 해시만 둔다(Redis 내용이 새어도 링크를 만들 수 없게).
 * - 가입 여부 숨기기: 계정이 있든 없든 응답이 같다. 대기 시간·하루 횟수도 계정이 없는 이메일에 똑같이 건다(429로 구분되지 않게).
 *   같은 IP의 하루 메일 요청 수(가입 인증번호와 합쳐 센다, EmailVerificationServiceImpl.DAILY_MAIL_REQUESTS_PER_IP)도 회원을 찾기 전에 센다.
 *   메일은 전용 스레드에서 보낸다. 요청 스레드에서 보내면 계정이 있을 때만 응답이 SMTP 시간(약 1초)만큼 늦어져 가입 여부가 드러난다.
 *   서버 전체 하루 발송 상한(가입 메일과 같이 센다)에 닿아도 오류 대신 보내지 않고 로그만 남긴다. 계정이 있을 때만 오류가 나면 드러나서다.
 * - 메일 스레드는 1개, 대기열은 MAX_QUEUE개다. 요청이 몰려도 스레드가 늘지 않는다. 대기열이 차거나 보내지 못하면 로그를 남기고
 *   서버 전체 발송 수만 되돌린다. 이메일별 대기 시간·횟수는 되돌리지 않는다. 계정이 있을 때만 되돌리면, 메일 서버 장애 중에
 *   "다시 요청했을 때 429가 나오는지"로 가입 여부가 드러난다.
 * - 새 토큰은 메일을 보낸 뒤에 최신 토큰으로 정한다(markLatest). 보내지 못한 링크 때문에 이미 받은 앞의 링크가 막히지 않게 한다.
 * - 실행기를 Spring 빈으로 등록하지 않는다(NotificationDispatcher와 같은 이유: 기본 실행기가 만들어지지 않는다).
 * - 확인(confirmReset)은 토큰을 먼저 꺼내 지운다(동시에 두 번 제출해도 하나만 성공). 회원 상태와 "링크를 만든 뒤 비밀번호가 바뀌었는지"는
 *   member가 회원을 잠그고 다시 확인한다(MemberService.resetPassword).
 */
@Slf4j
@Service
@Transactional(readOnly = true)
public class PasswordResetServiceImpl implements PasswordResetService {

    static final Duration TOKEN_TTL = Duration.ofMinutes(30);
    static final Duration REQUEST_COOLDOWN = Duration.ofMinutes(1);
    /** 한 이메일로 하루에 요청할 수 있는 수 */
    static final int DAILY_REQUESTS_PER_EMAIL = 5;
    /** 메일 대기열 크기. 서버 전체 하루 발송 상한(400)보다 작아도, 한 통이 길어야 10초(SMTP 제한)라 넉넉하다 */
    static final int MAX_QUEUE = 100;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final MemberService memberService;
    private final PasswordResetStore store;
    private final EmailVerificationStore sendCounter;
    private final VerificationMailSender mailSender;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    /** 맡겼지만 아직 끝나지 않은 발송 수. 테스트가 발송이 끝나기를 기다릴 때 쓴다 */
    private final AtomicInteger pending = new AtomicInteger();

    public PasswordResetServiceImpl(MemberService memberService, PasswordResetStore store,
            EmailVerificationStore sendCounter, VerificationMailSender mailSender,
            PasswordEncoder passwordEncoder, Clock clock) {
        this.memberService = memberService;
        this.store = store;
        this.sendCounter = sendCounter;
        this.mailSender = mailSender;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(MAX_QUEUE);
        executor.setThreadNamePrefix("password-reset-mail-");
        // 서버를 끌 때 대기 중인 메일을 최대 5초까지 마저 보낸다(Docker는 10초 뒤 강제 종료)
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(5);
        executor.initialize();
    }

    // DB는 회원 조회 한 번(member 쪽 트랜잭션)뿐이다. 클래스의 읽기 전용 트랜잭션이 걸리면 로그인 없이 열린 이 경로가 연결을 오래 잡는다
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void requestReset(String email, String clientIp) {
        String normalized = normalize(email);
        if (!store.startCooldown(normalized, REQUEST_COOLDOWN)) {
            throw new BusinessException(AuthErrorCode.PASSWORD_RESET_COOLDOWN);
        }
        String today = LocalDate.ofInstant(clock.instant(), SEOUL).toString();
        String ip = EmailVerificationServiceImpl.limitIp(clientIp);
        // 이메일별 수보다 먼저 센다. IP에서 막히면 이 이메일의 하루 수를 쓰지 않는다
        if (ip != null && sendCounter.incrementIpDailySends(ip, today) > EmailVerificationServiceImpl.DAILY_MAIL_REQUESTS_PER_IP) {
            sendCounter.undoIpDailySend(ip, today);
            EmailVerificationServiceImpl.logIpLimited(ip);
            // 다른 네트워크(모바일 데이터 등)로 바로 다시 요청할 수 있게 대기 시간도 풀어 준다.
            // 계정이 있든 없든 똑같이 풀리므로 가입 여부는 드러나지 않는다
            store.clearCooldown(normalized);
            throw new BusinessException(AuthErrorCode.MAIL_IP_LIMIT);
        }
        if (store.incrementDailyRequests(normalized) > DAILY_REQUESTS_PER_EMAIL) {
            // 보내지 않으므로 IP 수도 쓰지 않은 것으로 한다
            if (ip != null) {
                sendCounter.undoIpDailySend(ip, today);
            }
            throw new BusinessException(AuthErrorCode.PASSWORD_RESET_LIMIT);
        }
        MemberCredentialsResponse credentials = memberService.findCredentials(normalized).orElse(null);
        // 탈퇴 회원(익명화 전 포함)에게는 보내지 않는다. 복구는 로그인 화면에서 비밀번호로 한다
        if (credentials == null || credentials.withdrawn()) {
            return;
        }
        if (sendCounter.incrementGlobalDailySends(today) > EmailVerificationServiceImpl.DAILY_SENDS_TOTAL) {
            log.warn("오늘 메일 발송 상한({}건)에 닿아 비밀번호 재설정 메일을 보내지 않음",
                    EmailVerificationServiceImpl.DAILY_SENDS_TOTAL);
            sendCounter.undoGlobalDailySend(today);
            return;
        }

        String token = newToken();
        String tokenHash = sha256Hex(token);
        store.saveToken(tokenHash, credentials.id(), clock.instant(), TOKEN_TTL);
        sendLater(normalized, token, credentials.id(), tokenHash, today);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void confirmReset(String token, String newPassword) {
        if (token == null || token.isBlank()) {
            throw new BusinessException(AuthErrorCode.PASSWORD_RESET_TOKEN_INVALID);
        }
        PasswordResetEntry entry = store.consume(sha256Hex(token.strip()))
                .orElseThrow(() -> new BusinessException(AuthErrorCode.PASSWORD_RESET_TOKEN_INVALID));
        // 암호화(bcrypt)는 느려서 회원을 잠그기 전에 한다. 바꾼 시각은 암호화가 끝난 뒤에 잡는다.
        // 먼저 잡으면 암호화하는 동안 옛 비밀번호로 한 로그인이 바꾼 시각보다 늦은 것으로 기록되어 재발급 검사를 통과한다
        String encoded = passwordEncoder.encode(newPassword);
        Instant changedAt = clock.instant();
        if (!memberService.resetPassword(entry.memberId(), encoded, entry.issuedAt(), changedAt)) {
            throw new BusinessException(AuthErrorCode.PASSWORD_RESET_TOKEN_INVALID);
        }
    }

    /** 맡긴 메일을 모두 보냈는지. 테스트가 발송이 끝나기를 기다릴 때 쓴다 */
    public boolean isIdle() {
        return pending.get() == 0;
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }

    private void sendLater(String email, String token, Long memberId, String tokenHash, String today) {
        pending.incrementAndGet();
        try {
            executor.execute(() -> {
                try {
                    sendAndMarkLatest(email, token, memberId, tokenHash, today);
                } finally {
                    pending.decrementAndGet();
                }
            });
        } catch (RuntimeException e) {
            // 대기열이 찼거나 서버가 꺼지는 중
            pending.decrementAndGet();
            log.warn("비밀번호 재설정 메일을 대기열에 넣지 못함", e);
            undo(today);
        }
    }

    /**
     * 메일을 보내고, 보냈으면 그 링크를 최신 링크로 정한다. 두 단계를 나눠 처리한다.
     * 발송이 실패했을 때만 발송 수를 되돌린다. 메일은 나갔는데 최신 표시(Redis)가 오류면 발송 수는 그대로 두고
     * 한 번 더 시도한다. 최신 표시는 한 번에 일어나므로(RedisPasswordResetStore.MARK_LATEST) 실패하면 방금 보낸 링크는 쓸 수 없다
     */
    private void sendAndMarkLatest(String email, String token, Long memberId, String tokenHash, String today) {
        try {
            mailSender.sendPasswordResetLink(email, token);
        } catch (RuntimeException e) {
            log.error("비밀번호 재설정 메일 발송 실패", e);
            undo(today);
            return;
        }
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                if (!store.markLatest(memberId, tokenHash, TOKEN_TTL)) {
                    log.warn("재설정 메일이 링크 만료(30분) 뒤에 나가서 그 링크는 쓸 수 없음 memberId={}", memberId);
                }
                return;
            } catch (RuntimeException e) {
                if (attempt == 2) {
                    log.error("재설정 메일은 보냈지만 링크를 최신으로 표시하지 못해 그 링크는 쓸 수 없음 memberId={}",
                            memberId, e);
                }
            }
        }
    }

    /** 보내지 못한 메일은 서버 전체 발송 수에서만 뺀다(이메일별 제한은 그대로, 클래스 설명 참고) */
    private void undo(String today) {
        try {
            sendCounter.undoGlobalDailySend(today);
        } catch (RuntimeException e) {
            log.warn("메일 발송 수를 되돌리지 못함", e);
        }
    }

    /** 회원 이메일과 같은 표준 형태(Member.normalizeEmail과 같은 규칙) */
    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", e);
        }
    }
}
