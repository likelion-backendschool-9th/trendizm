package com.trendizm.backend.auth.support;

import com.trendizm.backend.auth.application.port.out.external.PasswordResetEntry;
import com.trendizm.backend.auth.application.port.out.external.PasswordResetStore;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 테스트용 비밀번호 재설정 저장소. 테스트 환경에는 Redis가 없어서 메모리에 저장한다(만료 시간은 지키지 않는다).
 * src/test에 있는 @Component라 모든 @SpringBootTest에서 RedisPasswordResetStore 대신 쓰인다(@Primary).
 * consume은 Redis 스크립트처럼 한 번에 하나만 실행한다(synchronized). 테스트끼리 섞이지 않게 @BeforeEach에서 clear()를 부른다.
 */
@Primary
@Component
public class InMemoryPasswordResetStore implements PasswordResetStore {

    private final Set<String> cooldowns = ConcurrentHashMap.newKeySet();
    private final Map<String, Long> dailyRequests = new ConcurrentHashMap<>();
    private final Map<String, PasswordResetEntry> tokens = new ConcurrentHashMap<>();
    private final Map<Long, String> latest = new ConcurrentHashMap<>();
    /** 남은 markLatest 실패 횟수(Redis 오류 흉내) */
    private int markLatestFailures;

    public synchronized void clear() {
        cooldowns.clear();
        dailyRequests.clear();
        tokens.clear();
        latest.clear();
        markLatestFailures = 0;
    }

    /** 다음 markLatest를 times번 실패시킨다(Redis 오류 흉내) */
    public synchronized void failMarkLatest(int times) {
        markLatestFailures = times;
    }

    /** 1분 대기를 푼다(서비스가 IP 한도에 막혔을 때, 테스트가 1분 지난 것처럼 할 때) */
    @Override
    public void clearCooldown(String email) {
        cooldowns.remove(email);
    }

    public long dailyRequests(String email) {
        return dailyRequests.getOrDefault(email, 0L);
    }

    public boolean isCoolingDown(String email) {
        return cooldowns.contains(email);
    }

    @Override
    public boolean startCooldown(String email, Duration cooldown) {
        return cooldowns.add(email);
    }

    @Override
    public long incrementDailyRequests(String email) {
        return dailyRequests.merge(email, 1L, Long::sum);
    }

    @Override
    public synchronized void saveToken(String tokenHash, Long memberId, Instant issuedAt, Duration ttl) {
        tokens.put(tokenHash, new PasswordResetEntry(memberId, issuedAt));
    }

    @Override
    public synchronized boolean markLatest(Long memberId, String tokenHash, Duration ttl) {
        if (markLatestFailures > 0) {
            markLatestFailures--;
            throw new IllegalStateException("Redis 오류 흉내");
        }
        // 만료는 지키지 않으므로 지운(쓴) 토큰만 만료된 것으로 본다
        if (!tokens.containsKey(tokenHash)) {
            return false;
        }
        latest.put(memberId, tokenHash);
        return true;
    }

    @Override
    public synchronized Optional<PasswordResetEntry> consume(String tokenHash) {
        PasswordResetEntry entry = tokens.remove(tokenHash);
        if (entry == null || !tokenHash.equals(latest.get(entry.memberId()))) {
            return Optional.empty();
        }
        latest.remove(entry.memberId());
        return Optional.of(entry);
    }
}
