package com.trendizm.backend.chat.adapter.out.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class RedisChatCancelStoreTest {

    private static final String KEY = "chat:outcome:7:abc";
    private static final Duration TTL = Duration.ofMinutes(3);

    private ValueOperations<String, String> valueOperations;
    private RedisChatCancelStore store;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        store = new RedisChatCancelStore(redisTemplate);
    }

    @Test
    @DisplayName("취소는 기록이 없을 때만 남긴다. 다시 취소해도 true이고, 이미 저장하기 시작했으면 false다")
    void 취소() {
        given(valueOperations.setIfAbsent(KEY, "canceled", TTL)).willReturn(true, false, false);
        given(valueOperations.get(KEY)).willReturn("canceled", "saving");

        assertThat(store.cancel(7L, "abc", TTL)).isTrue();
        assertThat(store.cancel(7L, "abc", TTL)).isTrue();
        assertThat(store.cancel(7L, "abc", TTL)).isFalse();
    }

    @Test
    @DisplayName("저장은 기록이 없을 때만 시작한다. 먼저 취소됐으면 false다")
    void 저장_시작() {
        given(valueOperations.setIfAbsent(KEY, "saving", TTL)).willReturn(true, false);

        assertThat(store.startSaving(7L, "abc", TTL)).isTrue();
        assertThat(store.startSaving(7L, "abc", TTL)).isFalse();
    }
}
