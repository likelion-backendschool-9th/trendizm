package com.trendizm.backend.lookup.adapter.out.redis;

import com.trendizm.backend.lookup.application.port.out.external.MemeSourceLock;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * Redis에 저장한다. lookup:meme-source-lock:{key} → 잡은 쪽의 token. 문서를 만드는 동안만 있다.
 * 푸는 것은 확인과 삭제를 한 번에 해야 해서 Lua 스크립트로 한다(RedisChatQuotaStore와 같다).
 */
@Component
@RequiredArgsConstructor
public class RedisMemeSourceLock implements MemeSourceLock {

    /** 잠금 값이 내 token일 때만 지운다 */
    static final RedisScript<Long> RELEASE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
              return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    @Override
    public boolean acquire(String key, String token, Duration ttl) {
        return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(redisKey(key), token, ttl));
    }

    @Override
    public void release(String key, String token) {
        redisTemplate.execute(RELEASE, List.of(redisKey(key)), token);
    }

    static String redisKey(String key) {
        return "lookup:meme-source-lock:" + key;
    }
}
