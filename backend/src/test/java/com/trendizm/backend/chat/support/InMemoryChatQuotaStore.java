package com.trendizm.backend.chat.support;

import com.trendizm.backend.chat.application.port.out.external.ChatQuotaStore;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 테스트용 ChatQuotaStore. Redis 없이 돌린다. 잠금 만료(ttl)는 흉내 내지 않는다 */
public class InMemoryChatQuotaStore implements ChatQuotaStore {

    private final Map<Long, String> locks = new ConcurrentHashMap<>();
    private final Map<String, Integer> counts = new ConcurrentHashMap<>();

    @Override
    public boolean acquire(Long userId, String token, Duration ttl) {
        return locks.putIfAbsent(userId, token) == null;
    }

    @Override
    public void release(Long userId, String token) {
        locks.remove(userId, token);
    }

    @Override
    public synchronized boolean use(Long userId, LocalDate day, int limit) {
        if (used(userId, day) >= limit) {
            return false;
        }
        counts.merge(day + ":" + userId, 1, Integer::sum);
        return true;
    }

    @Override
    public synchronized void refund(Long userId, LocalDate day) {
        counts.computeIfPresent(day + ":" + userId, (key, count) -> Math.max(0, count - 1));
    }

    @Override
    public int used(Long userId, LocalDate day) {
        return counts.getOrDefault(day + ":" + userId, 0);
    }

    @Override
    public synchronized boolean useGlobal(LocalDate day, int limit, int calls) {
        if (usedGlobal(day) + calls > limit) {
            return false;
        }
        counts.merge("global:" + day, calls, Integer::sum);
        return true;
    }

    @Override
    public synchronized void refundGlobal(LocalDate day, int calls) {
        counts.computeIfPresent("global:" + day, (key, count) -> Math.max(0, count - calls));
    }

    public int usedGlobal(LocalDate day) {
        return counts.getOrDefault("global:" + day, 0);
    }

    public boolean isLocked(Long userId) {
        return locks.containsKey(userId);
    }

    public void clear() {
        locks.clear();
        counts.clear();
    }
}
