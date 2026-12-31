package com.trendizm.backend.lookup.adapter.out.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

/** 실제 Redis 없이 어떤 키와 값으로 부르는지 확인한다. 스크립트 자체는 Redis에서만 돌아서 여기서는 실행하지 않는다 */
class RedisMemeSourceLockTest {

    @Test
    @DisplayName("잠금은 없을 때만 만료 시간과 함께 저장하고, 풀 때는 내 token을 넘겨 확인한다")
    @SuppressWarnings("unchecked")
    void 잠금() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        given(redisTemplate.opsForValue()).willReturn(values);
        given(values.setIfAbsent("lookup:meme-source-lock:abc", "token", Duration.ofSeconds(10))).willReturn(true, false);
        RedisMemeSourceLock lock = new RedisMemeSourceLock(redisTemplate);

        assertThat(lock.acquire("abc", "token", Duration.ofSeconds(10))).isTrue();
        assertThat(lock.acquire("abc", "token", Duration.ofSeconds(10))).isFalse();
        lock.release("abc", "token");

        verify(redisTemplate).execute(RedisMemeSourceLock.RELEASE, List.of("lookup:meme-source-lock:abc"), "token");
    }
}
