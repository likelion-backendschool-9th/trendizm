package com.trendizm.backend.item.adapter.out.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

/** 실제 Redis 없이 어떤 키와 값으로 부르는지 확인한다 */
class RedisItemViewStoreTest {

    private static final String KEY = "item:view:3:7";

    private ValueOperations<String, String> valueOperations;
    private RedisItemViewStore store;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        store = new RedisItemViewStore(redisTemplate);
    }

    @Test
    @DisplayName("글·회원별 키가 없을 때만 24시간 저장하고, 저장했을 때만 처음 본 것이다")
    void 처음_본_글() {
        given(valueOperations.setIfAbsent(KEY, "1", Duration.ofHours(24))).willReturn(true, false);

        assertThat(store.markViewed(3L, 7L)).isTrue();
        assertThat(store.markViewed(3L, 7L)).isFalse();
    }

    @Test
    @DisplayName("Redis에 연결하지 못하면 예외를 던지지 않고 처음 본 것으로 본다")
    void 레디스_장애() {
        given(valueOperations.setIfAbsent(KEY, "1", Duration.ofHours(24)))
                .willThrow(new RedisConnectionFailureException("연결 실패"));

        assertThat(store.markViewed(3L, 7L)).isTrue();
    }
}
