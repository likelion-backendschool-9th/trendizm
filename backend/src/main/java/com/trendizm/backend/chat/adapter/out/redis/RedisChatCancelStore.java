package com.trendizm.backend.chat.adapter.out.redis;

import com.trendizm.backend.chat.application.port.out.external.ChatCancelStore;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** chat:outcome:{회원 id}:{requestId} → canceled 또는 saving. 없을 때만 쓰므로(SET NX) 먼저 쓴 값이 남는다 */
@Component
@RequiredArgsConstructor
public class RedisChatCancelStore implements ChatCancelStore {

    private static final String CANCELED = "canceled";
    private static final String SAVING = "saving";

    private final StringRedisTemplate redisTemplate;

    /** 정지를 두 번 눌러도 처음과 같은 결과를 준다 */
    @Override
    public boolean cancel(Long userId, String requestId, Duration ttl) {
        return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key(userId, requestId), CANCELED, ttl))
                || isCanceled(userId, requestId);
    }

    @Override
    public boolean isCanceled(Long userId, String requestId) {
        return CANCELED.equals(redisTemplate.opsForValue().get(key(userId, requestId)));
    }

    @Override
    public boolean startSaving(Long userId, String requestId, Duration ttl) {
        return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key(userId, requestId), SAVING, ttl));
    }

    private static String key(Long userId, String requestId) {
        return "chat:outcome:" + userId + ":" + requestId;
    }
}
