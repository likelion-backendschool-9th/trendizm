package com.trendizm.backend.auth.adapter.out.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

/** 실제 Redis 없이, 횟수를 올리고 만료를 거는 일을 스크립트 한 번으로 보내는지 확인한다 */
class RedisEmailVerificationStoreTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private RedisEmailVerificationStore store;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        store = new RedisEmailVerificationStore(redisTemplate);
    }

    @Test
    @DisplayName("하루 발송 수는 INCR과 만료를 스크립트 하나로 보낸다 (사이에 끊겨 만료 없는 키가 남지 않게)")
    @SuppressWarnings("unchecked")
    void 발송_수_원자적() {
        given(redisTemplate.execute(eq(RedisEmailVerificationStore.INCREMENT), anyList(), anyString()))
                .willReturn(3L);

        assertThat(store.incrementDailySends("a@test.com")).isEqualTo(3);
        assertThat(store.incrementGlobalDailySends("2026-12-03")).isEqualTo(3);

        ArgumentCaptor<List<String>> keys = ArgumentCaptor.forClass(List.class);
        verify(redisTemplate).execute(eq(RedisEmailVerificationStore.INCREMENT), keys.capture(),
                eq(String.valueOf(Duration.ofDays(1).toMillis())));
        assertThat(keys.getValue().get(0)).startsWith("email_verify:daily:").doesNotContain("a@test.com");
        verify(redisTemplate).execute(RedisEmailVerificationStore.INCREMENT, List.of("email_verify:total:2026-12-03"),
                String.valueOf(Duration.ofDays(2).toMillis()));
        verify(valueOperations, never()).increment(anyString());
        verify(redisTemplate, never()).expire(anyString(), any(Duration.class));
    }

    @Test
    @DisplayName("틀린 횟수도 스크립트 하나로 올리고, 만료는 인증번호 키의 남은 시간에 맞춘다")
    @SuppressWarnings("unchecked")
    void 틀린_횟수_원자적() {
        given(redisTemplate.execute(eq(RedisEmailVerificationStore.INCREMENT_ATTEMPTS), anyList(), anyString()))
                .willReturn(1L);

        assertThat(store.incrementAttempts("a@test.com")).isEqualTo(1);

        ArgumentCaptor<List<String>> keys = ArgumentCaptor.forClass(List.class);
        verify(redisTemplate).execute(eq(RedisEmailVerificationStore.INCREMENT_ATTEMPTS), keys.capture(),
                eq(String.valueOf(Duration.ofMinutes(10).toMillis())));
        assertThat(keys.getValue()).hasSize(2);
        assertThat(keys.getValue().get(0)).startsWith("email_verify:attempts:");
        assertThat(keys.getValue().get(1)).startsWith("email_verify:code:");
        assertThat(keys.getValue().get(0).substring("email_verify:attempts:".length()))
                .isEqualTo(keys.getValue().get(1).substring("email_verify:code:".length()));
    }

    @Test
    @DisplayName("발송 실패로 되돌릴 때도 확인과 감소를 스크립트 하나로 한다 (키가 그사이 만료돼도 -1 키를 만들지 않게)")
    void 되돌리기_원자적() {
        store.undoSendCounts("a@test.com", "2026-12-03");

        verify(redisTemplate, times(2)).execute(eq(RedisEmailVerificationStore.DECREMENT_IF_POSITIVE), anyList());
        verify(redisTemplate).execute(RedisEmailVerificationStore.DECREMENT_IF_POSITIVE,
                List.of("email_verify:total:2026-12-03"));
        verify(valueOperations, never()).decrement(anyString());
    }

    @Test
    @DisplayName("IP별 하루 수는 날짜와 IP 해시로 된 키를 이틀 만료로 올리고, 되돌릴 때도 같은 키를 쓴다")
    @SuppressWarnings("unchecked")
    void IP별_하루_수() {
        given(redisTemplate.execute(eq(RedisEmailVerificationStore.INCREMENT), anyList(), anyString()))
                .willReturn(1L);

        assertThat(store.incrementIpDailySends("203.0.113.7", "2026-12-03")).isEqualTo(1);
        store.undoIpDailySend("203.0.113.7", "2026-12-03");

        ArgumentCaptor<List<String>> keys = ArgumentCaptor.forClass(List.class);
        verify(redisTemplate).execute(eq(RedisEmailVerificationStore.INCREMENT), keys.capture(),
                eq(String.valueOf(Duration.ofDays(2).toMillis())));
        String key = keys.getValue().get(0);
        assertThat(key).startsWith("email_verify:ip:2026-12-03:").doesNotContain("203.0.113.7");
        assertThat(key.substring("email_verify:ip:2026-12-03:".length())).hasSize(64);
        verify(redisTemplate).execute(RedisEmailVerificationStore.DECREMENT_IF_POSITIVE, List.of(key));
    }
}
