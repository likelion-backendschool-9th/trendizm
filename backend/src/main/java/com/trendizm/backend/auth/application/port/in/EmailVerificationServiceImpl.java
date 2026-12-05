package com.trendizm.backend.auth.application.port.in;

import com.trendizm.backend.auth.application.exception.AuthErrorCode;
import com.trendizm.backend.auth.application.port.EmailVerificationService;
import com.trendizm.backend.auth.application.port.out.EmailVerificationStore;
import com.trendizm.backend.auth.application.port.out.VerificationMailSender;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.member.application.port.MemberService;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 가입 전 이메일 인증 (A안: 인증을 마친 이메일만 가입할 수 있다. 인증하지 않은 계정은 DB에 생기지 않는다).
 * - 인증번호는 원문 대신 SHA-256 해시로 저장한다(리프레시 토큰과 같은 이유: Redis 내용이 새어도 번호를 알 수 없게).
 * - 번호를 확인하면 임의의 가입 토큰(32바이트)을 확인한 브라우저에 주고 해시만 저장한다. 가입은 이 토큰이 맞아야 된다.
 *   "인증된 이메일" 표시만 보면, 이메일 주소만 아는 다른 사람이 인증한 사람보다 먼저 그 이메일로 가입할 수 있다.
 * - 메일은 요청 스레드에서 보낸다. 메일을 보내는 동안 DB 연결을 쥐지 않도록 트랜잭션 밖(NOT_SUPPORTED)에서 실행한다.
 * - 하루 전체 발송 수에 상한을 둔다. Gmail은 하루 발송 수 제한이 있어, 남이 다른 주소로 마구 요청해도 그 한도를 다 쓰지 않게 한다.
 * - 같은 IP에서 하루에 요청할 수 있는 메일 수(DAILY_MAIL_REQUESTS_PER_IP)도 둔다. 비밀번호 찾기 메일과 합쳐 센다.
 *   가입 쪽은 보내지 못하면(상한·발송 실패) 되돌려 "보낸 수"를 세고, 비밀번호 찾기 쪽은 가입 여부를 숨기려고 되돌리지 않아
 *   "요청 수"를 센다. IPv6는 한 사람이 /64 대역을 통째로 받는 경우가 많아 앞 64비트로 묶어 센다.
 *   이것이 없으면 한 곳에서 다른 이메일로 계속 요청해 서버 전체 상한을 다 쓰고, 그날은 아무도 가입·비밀번호 찾기를 못 한다(#163).
 *   proxy(nginx)의 IP별 속도 제한은 하루 수를 막지 못한다(가장 느린 값도 1분 1번).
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
    /**
     * 같은 IP에서 하루에 요청할 수 있는 메일 수(가입 인증번호 + 비밀번호 찾기). 강의실·발표장처럼 여러 명이 한 IP로
     * 가입하는 경우를 생각해 넉넉하게 두되, 한 IP가 서버 전체 상한(400)을 다 쓰지 못하게 그보다 한참 작게 둔다
     */
    static final int DAILY_MAIL_REQUESTS_PER_IP = 50;
    /** 각 칸 0~255인 IPv4. "1.2.3"처럼 칸이 모자란 값은 InetAddress가 다른 주소로 바꿔 읽어서 받지 않는다 */
    private static final Pattern IPV4 =
            Pattern.compile("((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)");
    /** IP가 없다는 경고를 남겼는지(서버를 켠 뒤 한 번만 남긴다) */
    private static final AtomicBoolean IP_MISSING_WARNED = new AtomicBoolean();
    static final int MAX_ATTEMPTS = 5;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final MemberService memberService;
    private final EmailVerificationStore store;
    private final VerificationMailSender mailSender;
    private final Clock clock;

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void sendSignupCode(String email, String clientIp) {
        String normalized = normalize(email);
        if (!memberService.isEmailAvailable(normalized)) {
            throw new BusinessException(AuthErrorCode.EMAIL_ALREADY_REGISTERED);
        }
        if (!store.startCooldown(normalized, RESEND_COOLDOWN)) {
            throw new BusinessException(AuthErrorCode.EMAIL_CODE_COOLDOWN);
        }
        String today = LocalDate.ofInstant(clock.instant(), SEOUL).toString();
        String ip = limitIp(clientIp);
        // 이메일별 수보다 먼저 센다. IP에서 막히면 이 이메일의 하루 수를 쓰지 않는다
        if (ip != null && store.incrementIpDailySends(ip, today) > DAILY_MAIL_REQUESTS_PER_IP) {
            store.undoIpDailySend(ip, today);
            logIpLimited(ip);
            // 다른 네트워크(모바일 데이터 등)로 바로 다시 받을 수 있게 이메일 대기 시간도 풀어 준다
            store.clearCooldown(normalized);
            throw new BusinessException(AuthErrorCode.MAIL_IP_LIMIT);
        }
        if (store.incrementDailySends(normalized) > DAILY_SENDS_PER_EMAIL) {
            // 보내지 않으므로 IP 수도 쓰지 않은 것으로 한다
            undoIp(ip, today);
            throw new BusinessException(AuthErrorCode.EMAIL_SEND_LIMIT);
        }
        if (store.incrementGlobalDailySends(today) > DAILY_SENDS_TOTAL) {
            log.warn("오늘 인증 메일 발송 상한({}건)에 닿음", DAILY_SENDS_TOTAL);
            // 보내지 않았으므로 이 이메일과 IP의 횟수도 쓰지 않은 것으로 한다
            store.undoSendCounts(normalized, today);
            undoIp(ip, today);
            throw new BusinessException(AuthErrorCode.EMAIL_SEND_LIMIT);
        }

        String code = newCode();
        store.saveCode(normalized, hash(normalized, code), CODE_TTL);
        try {
            mailSender.sendSignupCode(normalized, code);
        } catch (RuntimeException e) {
            // 메일 서버 장애로 실패한 요청은 없던 일로 한다. 횟수가 남으면 복구된 뒤에도 하루 동안 받지 못한다
            log.error("인증 메일 발송 실패", e);
            store.deleteCode(normalized);
            store.clearCooldown(normalized);
            store.undoSendCounts(normalized, today);
            undoIp(ip, today);
            throw new BusinessException(AuthErrorCode.EMAIL_SEND_FAILED);
        }
    }

    // Redis만 쓴다. 클래스의 읽기 전용 트랜잭션이 걸리면 로그인 없이 열린 이 경로가 DB 연결을 하나씩 잡는다
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public String confirmSignupCode(String email, String code) {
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
        String token = newToken();
        store.markVerified(normalized, tokenHash(token), VERIFIED_TTL);
        return token;
    }

    /** 가입 토큰이 이 이메일을 확인할 때 준 것과 같은지. AuthServiceImpl.signup이 쓴다 */
    static boolean matchesToken(EmailVerificationStore store, String normalizedEmail, String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        return store.findVerifiedTokenHash(normalizedEmail)
                .map(saved -> MessageDigest.isEqual(saved.getBytes(StandardCharsets.US_ASCII),
                        tokenHash(token.strip()).getBytes(StandardCharsets.US_ASCII)))
                .orElse(false);
    }

    /**
     * IP별 제한에 쓸 값(validIp). 값이 없거나 IP가 아니면 null이고 IP별 제한을 건너뛴다.
     * 그럴 때는 서버를 켠 뒤 한 번만 경고를 남긴다. 운영에서는 proxy가 늘 넣으므로, 경고가 보이면 IP를 넘기는 길이 끊긴 것이다
     * (예: 메일 요청에 catch-all이 아닌 전용 BFF route를 만들어 x-real-ip를 넘기지 않음). 로컬 실행에서는 늘 남는다
     */
    static String limitIp(String clientIp) {
        String ip = validIp(clientIp);
        if (ip == null && IP_MISSING_WARNED.compareAndSet(false, true)) {
            log.warn("메일 요청에 사용자 IP(X-Real-IP)가 없거나 IP가 아니어서 IP별 하루 제한을 건너뜀. 운영이면 IP 전달 경로를 확인할 것");
        }
        return ip;
    }

    /** IP별 하루 한도에 막힌 요청을 남긴다. 사용자가 "메일이 안 와요"라고 할 때 원인을 찾을 수 있게(proxy가 IP당 1분 6번으로 묶어 양이 적다) */
    static void logIpLimited(String ip) {
        log.info("메일 요청 IP별 하루 한도({}번)에 막힘: {}", DAILY_MAIL_REQUESTS_PER_IP, ip);
    }

    /**
     * IP별 제한에 쓸 값. IPv4는 주소 그대로, IPv6는 앞 64비트(/64 대역)다. IPv4가 들어간 IPv6(::ffff:a.b.c.d)는 IPv4로 본다.
     * 비었거나 IP가 아니면 null이다. 이름을 DNS로 찾지 않게, InetAddress에는 IP 글자만 넘긴다:
     * IPv4는 점 네 칸(각 0~255)만, IPv6는 콜론이 있는 값만(콜론이 있으면 InetAddress가 IPv6 글자로만 읽고 이름으로 찾지 않는다).
     * proxy가 넘긴 값만 오지만(백엔드는 바깥에 열려 있지 않다), 로컬 실행에서는 브라우저가 보낸 값이 그대로 온다
     */
    static String validIp(String clientIp) {
        if (clientIp == null) {
            return null;
        }
        String ip = clientIp.strip();
        if (ip.isEmpty() || ip.length() > 45) {
            return null;
        }
        if (ip.indexOf(':') < 0) {
            return IPV4.matcher(ip).matches() ? ip : null;
        }
        if (!ip.matches("[0-9A-Fa-f.:]+")) {
            return null;
        }
        try {
            InetAddress address = InetAddress.getByName(ip);
            if (address instanceof Inet6Address) {
                return HexFormat.of().formatHex(address.getAddress(), 0, 8) + "::/64";
            }
            return address.getHostAddress();
        } catch (UnknownHostException e) {
            return null;
        }
    }

    private void undoIp(String ip, String today) {
        if (ip != null) {
            store.undoIpDailySend(ip, today);
        }
    }

    /** 회원 이메일과 같은 표준 형태(member 도메인의 Member.normalizeEmail과 같은 규칙) */
    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String tokenHash(String token) {
        return sha256Hex(token);
    }

    private static String newCode() {
        return "%06d".formatted(RANDOM.nextInt(1_000_000));
    }

    /** 같은 번호라도 이메일마다 다른 해시가 되게 이메일을 함께 넣는다 */
    private static String hash(String email, String code) {
        return sha256Hex(email + ":" + code);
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
