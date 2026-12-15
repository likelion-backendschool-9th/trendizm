package com.trendizm.backend.chat.support;

import com.trendizm.backend.chat.application.port.out.external.ChatCancelStore;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 테스트용 ChatCancelStore. Redis 없이 돌린다. 만료(ttl)는 흉내 내지 않는다 */
public class InMemoryChatCancelStore implements ChatCancelStore {

    private final Map<String, String> outcomes = new ConcurrentHashMap<>();
    private volatile boolean failing;

    /** true면 Redis에 연결할 수 없을 때처럼 확인이 실패한다 */
    public void fail(boolean failing) {
        this.failing = failing;
    }

    private void checkConnection() {
        if (failing) {
            throw new IllegalStateException("Redis 연결 실패");
        }
    }

    @Override
    public boolean cancel(Long userId, String requestId, Duration ttl) {
        return !"saving".equals(outcomes.putIfAbsent(userId + ":" + requestId, "canceled"));
    }

    @Override
    public boolean isCanceled(Long userId, String requestId) {
        checkConnection();
        return "canceled".equals(outcomes.get(userId + ":" + requestId));
    }

    @Override
    public boolean startSaving(Long userId, String requestId, Duration ttl) {
        checkConnection();
        return outcomes.putIfAbsent(userId + ":" + requestId, "saving") == null;
    }
}
