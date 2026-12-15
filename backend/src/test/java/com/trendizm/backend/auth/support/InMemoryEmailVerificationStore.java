package com.trendizm.backend.auth.support;

import com.trendizm.backend.auth.application.port.out.external.EmailVerificationStore;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 테스트용 이메일 인증 저장소. 테스트 환경에는 Redis가 없어서 메모리에 저장한다(만료 시간은 지키지 않는다).
 * src/test에 있는 @Component라 모든 @SpringBootTest에서 RedisEmailVerificationStore 대신 쓰인다(@Primary).
 * 테스트끼리 섞이지 않게 @BeforeEach에서 clear()를 부른다.
 */
@Primary
@Component
public class InMemoryEmailVerificationStore implements EmailVerificationStore {

    private final Set<String> cooldowns = ConcurrentHashMap.newKeySet();
    private final Map<String, Long> dailySends = new ConcurrentHashMap<>();
    private final Map<String, Long> globalSends = new ConcurrentHashMap<>();
    /** 키는 "ip|날짜" */
    private final Map<String, Long> ipSends = new ConcurrentHashMap<>();
    private final Map<String, String> codes = new ConcurrentHashMap<>();
    private final Map<String, Long> attempts = new ConcurrentHashMap<>();
    private final Map<String, String> verified = new ConcurrentHashMap<>();

    public void clear() {
        cooldowns.clear();
        dailySends.clear();
        globalSends.clear();
        ipSends.clear();
        codes.clear();
        attempts.clear();
        verified.clear();
    }

    @Override
    public boolean startCooldown(String email, Duration cooldown) {
        return cooldowns.add(email);
    }

    @Override
    public void clearCooldown(String email) {
        cooldowns.remove(email);
    }

    @Override
    public long incrementDailySends(String email) {
        return dailySends.merge(email, 1L, Long::sum);
    }

    @Override
    public long incrementGlobalDailySends(String dateKey) {
        return globalSends.merge(dateKey, 1L, Long::sum);
    }

    @Override
    public void undoSendCounts(String email, String dateKey) {
        dailySends.computeIfPresent(email, (key, count) -> count > 0 ? count - 1 : 0L);
        globalSends.computeIfPresent(dateKey, (key, count) -> count > 0 ? count - 1 : 0L);
    }

    @Override
    public void undoGlobalDailySend(String dateKey) {
        globalSends.computeIfPresent(dateKey, (key, count) -> count > 0 ? count - 1 : 0L);
    }

    @Override
    public long incrementIpDailySends(String ip, String dateKey) {
        return ipSends.merge(ip + "|" + dateKey, 1L, Long::sum);
    }

    @Override
    public void undoIpDailySend(String ip, String dateKey) {
        ipSends.computeIfPresent(ip + "|" + dateKey, (key, count) -> count > 0 ? count - 1 : 0L);
    }

    /** 이 IP에서 요청한 메일 수, 날짜 구분 없이 합친 값(테스트 확인용) */
    public long ipSends(String ip) {
        return ipSends.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(ip + "|"))
                .mapToLong(Map.Entry::getValue)
                .sum();
    }

    /** IP별 수를 센 IP 종류 수(테스트 확인용) */
    public long ipKeyCount() {
        return ipSends.keySet().stream().map(key -> key.substring(0, key.indexOf('|'))).distinct().count();
    }

    /** 서버 전체 그날 보낸 수(테스트 확인용) */
    public long globalSends(String dateKey) {
        return globalSends.getOrDefault(dateKey, 0L);
    }

    /** 이 이메일로 오늘 보낸 수(테스트 확인용) */
    public long dailySends(String email) {
        return dailySends.getOrDefault(email, 0L);
    }

    @Override
    public void saveCode(String email, String codeHash, Duration ttl) {
        codes.put(email, codeHash);
        attempts.remove(email);
    }

    @Override
    public Optional<String> findCodeHash(String email) {
        return Optional.ofNullable(codes.get(email));
    }

    @Override
    public long incrementAttempts(String email) {
        return attempts.merge(email, 1L, Long::sum);
    }

    @Override
    public void deleteCode(String email) {
        codes.remove(email);
        attempts.remove(email);
    }

    @Override
    public void markVerified(String email, String tokenHash, Duration ttl) {
        verified.put(email, tokenHash);
    }

    @Override
    public Optional<String> findVerifiedTokenHash(String email) {
        return Optional.ofNullable(verified.get(email));
    }

    /** 확인을 마친 이메일인지(테스트 확인용) */
    public boolean isVerified(String email) {
        return verified.containsKey(email);
    }

    /**
     * 다른 테스트에서 인증 단계를 건너뛰고 가입할 때 쓴다. 이 이메일을 확인한 것으로 표시하고 가입 토큰을 돌려준다.
     * 토큰 해시는 EmailVerificationServiceImpl과 같은 SHA-256
     */
    public String verify(String email) {
        String token = "test-token-" + email;
        verified.put(email, sha256Hex(token));
        return token;
    }

    private static String sha256Hex(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void clearVerified(String email) {
        verified.remove(email);
    }
}
