package com.trendizm.backend.activity.support;

import com.trendizm.backend.activity.application.port.out.external.ActivityDedupStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 테스트용 중복 방지 표시. Redis 대신 메모리에 두고, 만료는 주입된 Clock 기준으로 흉내 낸다(테스트가 시각을 넘기면 풀린다).
 * src/test의 @Component라 모든 @SpringBootTest에서 RedisActivityDedupStore 대신 쓰인다(@Primary). 테스트마다 clear()로 비운다
 */
@Primary
@Component
public class InMemoryActivityDedupStore implements ActivityDedupStore {

    private final Map<String, Instant> until = new ConcurrentHashMap<>();
    private final Clock clock;

    public InMemoryActivityDedupStore(Clock clock) {
        this.clock = clock;
    }

    public void clear() {
        until.clear();
    }

    @Override
    public boolean firstWithin(String key, Duration ttl) {
        Instant now = clock.instant();
        Instant expires = until.get(key);
        if (expires != null && now.isBefore(expires)) {
            return false;
        }
        until.put(key, now.plus(ttl));
        return true;
    }
}
