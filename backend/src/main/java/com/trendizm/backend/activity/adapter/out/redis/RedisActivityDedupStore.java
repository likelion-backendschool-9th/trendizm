package com.trendizm.backend.activity.adapter.out.redis;

import com.trendizm.backend.activity.application.port.out.external.ActivityDedupStore;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** 키가 없을 때만 ttl 동안 저장한다(SET NX EX). Redis에 문제가 있으면 처음 본 것으로 본다(기록이 빠지는 것보다 겹치는 편이 낫다) */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisActivityDedupStore implements ActivityDedupStore {

    private final StringRedisTemplate redisTemplate;

    @Override
    public boolean firstWithin(String key, Duration ttl) {
        try {
            return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key, "1", ttl));
        } catch (DataAccessException e) {
            log.warn("활동 기록 중복 확인 실패(그대로 기록) key={}: {}", key, e.getMessage());
            return true;
        }
    }
}
