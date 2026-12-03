package com.trendizm.backend.auth.support;

import com.trendizm.backend.auth.application.port.out.EmailVerificationStore;
import java.time.Duration;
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
    private final Map<String, String> codes = new ConcurrentHashMap<>();
    private final Map<String, Long> attempts = new ConcurrentHashMap<>();
    private final Set<String> verified = ConcurrentHashMap.newKeySet();

    public void clear() {
        cooldowns.clear();
        dailySends.clear();
        globalSends.clear();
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
    public void markVerified(String email, Duration ttl) {
        verified.add(email);
    }

    @Override
    public boolean isVerified(String email) {
        return verified.contains(email);
    }

    @Override
    public void clearVerified(String email) {
        verified.remove(email);
    }
}
