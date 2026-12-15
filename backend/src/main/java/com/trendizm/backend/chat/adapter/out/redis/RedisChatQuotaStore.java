package com.trendizm.backend.chat.adapter.out.redis;

import com.trendizm.backend.chat.application.port.out.external.ChatQuotaStore;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * Redis에 저장한다.
 * - chat:lock:{회원 id} → 잡은 쪽의 token. 답변을 만드는 동안만 있다.
 * - chat:count:{날짜}:{회원 id} → 그날 쓴 질문 수. 날짜가 키에 있어서 자정이 지나면 저절로 새로 세고, 이틀 뒤 지워진다.
 * - chat:global:{날짜} → 서버 전체에서 그날 쓴 답변 모델(Flash Lite) 호출 수. 질문 하나에 여러 번일 수 있어 개수를 받는 스크립트로 세고 이틀 뒤 지워진다.
 * 확인과 변경을 한 번에 해야 하는 것은 Lua 스크립트로 한다(Redis가 스크립트 하나를 끊지 않고 실행한다).
 */
@Component
@RequiredArgsConstructor
public class RedisChatQuotaStore implements ChatQuotaStore {

    private static final Duration COUNT_TTL = Duration.ofDays(2);

    /** 잠금 값이 내 token일 때만 지운다 */
    static final RedisScript<Long> RELEASE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
              return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    /** 한도 안이면 하나 늘리고 1, 이미 다 썼으면 그대로 두고 0 */
    static final RedisScript<Long> USE = new DefaultRedisScript<>("""
            if tonumber(redis.call('GET', KEYS[1]) or '0') >= tonumber(ARGV[1]) then
              return 0
            end
            redis.call('INCR', KEYS[1])
            redis.call('EXPIRE', KEYS[1], ARGV[2])
            return 1
            """, Long.class);

    /** 0보다 클 때만 하나 줄인다. DECR은 만료 시간을 바꾸지 않는다 */
    static final RedisScript<Long> REFUND = new DefaultRedisScript<>("""
            if tonumber(redis.call('GET', KEYS[1]) or '0') > 0 then
              redis.call('DECR', KEYS[1])
              return 1
            end
            return 0
            """, Long.class);

    /** ARGV[3]개를 더해도 한도 안이면 그만큼 늘리고 1, 넘으면 그대로 두고 0 */
    static final RedisScript<Long> USE_MANY = new DefaultRedisScript<>("""
            if tonumber(redis.call('GET', KEYS[1]) or '0') + tonumber(ARGV[3]) > tonumber(ARGV[1]) then
              return 0
            end
            redis.call('INCRBY', KEYS[1], ARGV[3])
            redis.call('EXPIRE', KEYS[1], ARGV[2])
            return 1
            """, Long.class);

    /** ARGV[1]개를 줄이되 0 아래로는 내려가지 않는다. DECRBY는 만료 시간을 바꾸지 않는다 */
    static final RedisScript<Long> REFUND_MANY = new DefaultRedisScript<>("""
            local n = math.min(tonumber(redis.call('GET', KEYS[1]) or '0'), tonumber(ARGV[1]))
            if n > 0 then
              redis.call('DECRBY', KEYS[1], n)
            end
            return n
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    @Override
    public boolean acquire(Long userId, String token, Duration ttl) {
        return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(lockKey(userId), token, ttl));
    }

    @Override
    public void release(Long userId, String token) {
        redisTemplate.execute(RELEASE, List.of(lockKey(userId)), token);
    }

    @Override
    public boolean use(Long userId, LocalDate day, int limit) {
        Long used = redisTemplate.execute(USE, List.of(countKey(userId, day)),
                String.valueOf(limit), String.valueOf(COUNT_TTL.toSeconds()));
        return Long.valueOf(1).equals(used);
    }

    @Override
    public int used(Long userId, LocalDate day) {
        String used = redisTemplate.opsForValue().get(countKey(userId, day));
        return used == null ? 0 : Integer.parseInt(used);
    }

    @Override
    public void refund(Long userId, LocalDate day) {
        redisTemplate.execute(REFUND, List.of(countKey(userId, day)));
    }

    @Override
    public boolean useGlobal(LocalDate day, int limit, int calls) {
        Long used = redisTemplate.execute(USE_MANY, List.of(globalKey(day)),
                String.valueOf(limit), String.valueOf(COUNT_TTL.toSeconds()), String.valueOf(calls));
        return Long.valueOf(1).equals(used);
    }

    @Override
    public void refundGlobal(LocalDate day, int calls) {
        redisTemplate.execute(REFUND_MANY, List.of(globalKey(day)), String.valueOf(calls));
    }

    private static String lockKey(Long userId) {
        return "chat:lock:" + userId;
    }

    private static String countKey(Long userId, LocalDate day) {
        return "chat:count:" + day + ":" + userId;
    }

    private static String globalKey(LocalDate day) {
        return "chat:global:" + day;
    }
}
