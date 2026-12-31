package com.trendizm.backend.lookup.support;

import com.trendizm.backend.lookup.application.port.out.external.MemeSourceLock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 테스트용 같은 단어·출처 잠금. Redis 대신 메모리에 둔다. 만료(ttl)는 흉내 내지 않는다(테스트는 늘 풀고 끝난다).
 * src/test의 @Component라 모든 @SpringBootTest에서 RedisMemeSourceLock 대신 쓰인다(@Primary).
 */
@Primary
@Component
public class InMemoryMemeSourceLock implements MemeSourceLock {

    private final Map<String, String> locks = new ConcurrentHashMap<>();

    @Override
    public boolean acquire(String key, String token, Duration ttl) {
        return locks.putIfAbsent(key, token) == null;
    }

    @Override
    public void release(String key, String token) {
        locks.remove(key, token);
    }

    /** 잡혀 있는 잠금 수. 테스트가 끝난 뒤 남은 잠금이 없는지 확인할 때 쓴다 */
    public int size() {
        return locks.size();
    }
}
