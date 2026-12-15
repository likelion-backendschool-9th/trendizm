package com.trendizm.backend.aianalysis.adapter.out.redis;

import com.trendizm.backend.aianalysis.application.port.out.external.AnalysisQuotaStore;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * ai-analysis:count:{날짜} → 그날 AI 검토 수. 날짜가 키에 있어서 날이 바뀌면 저절로 새로 세고, 이틀 뒤 지워진다.
 * 확인과 늘리기를 한 번에 해야 해서 Lua 스크립트로 한다(챗봇 하루 질문 수와 같은 방식)
 */
@Component
@RequiredArgsConstructor
public class RedisAnalysisQuotaStore implements AnalysisQuotaStore {

    private static final Duration COUNT_TTL = Duration.ofDays(2);

    /** 한도 안이면 하나 늘리고 1, 이미 다 썼으면 그대로 두고 0 */
    static final RedisScript<Long> USE = new DefaultRedisScript<>("""
            if tonumber(redis.call('GET', KEYS[1]) or '0') >= tonumber(ARGV[1]) then
              return 0
            end
            redis.call('INCR', KEYS[1])
            redis.call('EXPIRE', KEYS[1], ARGV[2])
            return 1
            """, Long.class);

    /** 0보다 클 때만 하나 줄인다 */
    static final RedisScript<Long> REFUND = new DefaultRedisScript<>("""
            if tonumber(redis.call('GET', KEYS[1]) or '0') > 0 then
              redis.call('DECR', KEYS[1])
              return 1
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    static String countKey(LocalDate day) {
        return "ai-analysis:count:" + day;
    }

    @Override
    public boolean use(LocalDate day, int limit) {
        Long used = redisTemplate.execute(USE, List.of(countKey(day)), String.valueOf(limit),
                String.valueOf(COUNT_TTL.toSeconds()));
        return Long.valueOf(1).equals(used);
    }

    @Override
    public void refund(LocalDate day) {
        redisTemplate.execute(REFUND, List.of(countKey(day)));
    }
}
