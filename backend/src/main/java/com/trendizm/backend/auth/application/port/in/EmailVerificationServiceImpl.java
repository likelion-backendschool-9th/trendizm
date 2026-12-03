package com.trendizm.backend.auth.application.port.in;

import com.trendizm.backend.auth.application.exception.AuthErrorCode;
import com.trendizm.backend.auth.application.port.EmailVerificationService;
import com.trendizm.backend.auth.application.port.out.EmailVerificationStore;
import com.trendizm.backend.auth.application.port.out.VerificationMailSender;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.member.application.port.MemberService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 가입 전 이메일 인증 (A안: 인증을 마친 이메일만 가입할 수 있다. 인증하지 않은 계정은 DB에 생기지 않는다).
 * - 인증번호는 원문 대신 SHA-256 해시로 저장한다(리프레시 토큰과 같은 이유: Redis 내용이 새어도 번호를 알 수 없게).
 * - 메일은 요청 스레드에서 보낸다. 메일을 보내는 동안 DB 연결을 쥐지 않도록 트랜잭션 밖(NOT_SUPPORTED)에서 실행한다.
 * - 하루 전체 발송 수에 상한을 둔다. Gmail은 하루 발송 수 제한이 있어, 남이 다른 주소로 마구 요청해도 그 한도를 다 쓰지 않게 한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmailVerificationServiceImpl implements EmailVerificationService {

    static final Duration CODE_TTL = Duration.ofMinutes(10);
    static final Duration VERIFIED_TTL = Duration.ofMinutes(30);
    static final Duration RESEND_COOLDOWN = Duration.ofMinutes(1);
    /** 한 이메일로 하루에 받을 수 있는 인증번호 수 */
    static final int DAILY_SENDS_PER_EMAIL = 5;
    /** 서버 전체 하루 발송 상한. Gmail 하루 한도(약 500)보다 낮게 둔다 */
    static final int DAILY_SENDS_TOTAL = 400;
    static final int MAX_ATTEMPTS = 5;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final MemberService memberService;
    private final EmailVerificationStore store;
    private final VerificationMailSender mailSender;
    private final Clock clock;

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void sendSignupCode(String email) {
        String normalized = normalize(email);
        if (!memberService.isEmailAvailable(normalized)) {
            throw new BusinessException(AuthErrorCode.EMAIL_ALREADY_REGISTERED);
        }
        if (!store.startCooldown(normalized, RESEND_COOLDOWN)) {
            throw new BusinessException(AuthErrorCode.EMAIL_CODE_COOLDOWN);
        }
        if (store.incrementDailySends(normalized) > DAILY_SENDS_PER_EMAIL) {
            throw new BusinessException(AuthErrorCode.EMAIL_SEND_LIMIT);
        }
        String today = LocalDate.ofInstant(clock.instant(), SEOUL).toString();
        if (store.incrementGlobalDailySends(today) > DAILY_SENDS_TOTAL) {
            log.warn("오늘 인증 메일 발송 상한({}건)에 닿음", DAILY_SENDS_TOTAL);
            throw new BusinessException(AuthErrorCode.EMAIL_SEND_LIMIT);
        }

        String code = newCode();
        store.saveCode(normalized, hash(normalized, code), CODE_TTL);
        try {
            mailSender.sendSignupCode(normalized, code);
        } catch (RuntimeException e) {
            log.error("인증 메일 발송 실패", e);
            store.deleteCode(normalized);
            store.clearCooldown(normalized);
            throw new BusinessException(AuthErrorCode.EMAIL_SEND_FAILED);
        }
    }

    @Override
    public void confirmSignupCode(String email, String code) {
        String normalized = normalize(email);
        String saved = store.findCodeHash(normalized)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.EMAIL_CODE_EXPIRED));
        long attempts = store.incrementAttempts(normalized);
        if (attempts > MAX_ATTEMPTS) {
            store.deleteCode(normalized);
            throw new BusinessException(AuthErrorCode.EMAIL_CODE_EXPIRED);
        }
        if (!MessageDigest.isEqual(saved.getBytes(StandardCharsets.US_ASCII),
                hash(normalized, code.strip()).getBytes(StandardCharsets.US_ASCII))) {
            long left = MAX_ATTEMPTS - attempts;
            if (left <= 0) {
                store.deleteCode(normalized);
                throw new BusinessException(AuthErrorCode.EMAIL_CODE_EXPIRED,
                        "인증번호를 5번 틀렸어요. 인증번호를 다시 받아 주세요.");
            }
            throw new BusinessException(AuthErrorCode.EMAIL_CODE_MISMATCH,
                    "인증번호가 맞지 않아요. " + left + "번 더 입력할 수 있어요.");
        }
        store.deleteCode(normalized);
        store.markVerified(normalized, VERIFIED_TTL);
    }

    /** 회원 이메일과 같은 표준 형태(member 도메인의 Member.normalizeEmail과 같은 규칙) */
    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static String newCode() {
        return "%06d".formatted(RANDOM.nextInt(1_000_000));
    }

    /** 같은 번호라도 이메일마다 다른 해시가 되게 이메일을 함께 넣는다 */
    private static String hash(String email, String code) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((email + ":" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", e);
        }
    }
}
