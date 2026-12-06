package com.trendizm.backend.activity.adapter.out.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class RedisActivityDedupStoreTest {

    @Test
    @DisplayName("키가 없을 때만 저장하고 처음으로 본다. Redis에 연결하지 못하면 처음으로 본다(기록은 남긴다)")
    @SuppressWarnings("unchecked")
    void 처음_본_기록() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        given(redisTemplate.opsForValue()).willReturn(values);
        RedisActivityDedupStore store = new RedisActivityDedupStore(redisTemplate);
        Duration ttl = Duration.ofMinutes(10);

        given(values.setIfAbsent("k", "1", ttl)).willReturn(true, false);
        assertThat(store.firstWithin("k", ttl)).isTrue();
        assertThat(store.firstWithin("k", ttl)).isFalse();

        given(values.setIfAbsent("e", "1", ttl)).willThrow(new RedisConnectionFailureException("연결 실패"));
        assertThat(store.firstWithin("e", ttl)).isTrue();
    }
}
