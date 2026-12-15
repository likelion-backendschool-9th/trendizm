package com.trendizm.backend.auth.adapter.out.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.trendizm.backend.auth.application.port.out.external.PasswordResetEntry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

/** 실제 Redis 없이, 토큰을 꺼내고 지우는 일을 스크립트 한 번으로 보내는지 확인한다 */
class RedisPasswordResetStoreTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private RedisPasswordResetStore store;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        store = new RedisPasswordResetStore(redisTemplate);
    }

    @Test
    @DisplayName("토큰 키에는 회원 id와 만든 시각(밀리초로 줄이지 않음)을, 최신 표시는 따로 회원 키에 둔다")
    void 저장() {
        Instant issuedAt = Instant.parse("2026-12-04T03:00:00.123456Z");
        store.saveToken("hash", 7L, issuedAt, Duration.ofMinutes(30));
        verify(valueOperations).set("password_reset:token:hash", "7:2026-12-04T03:00:00.123456Z", Duration.ofMinutes(30));
        verify(valueOperations, never()).set(eq("password_reset:member:7"), anyString(), any(Duration.class));

        // 메일을 보낸 때부터 다시 30분: 토큰 만료 다시 걸기와 최신 표시를 스크립트 하나로
        given(redisTemplate.execute(eq(RedisPasswordResetStore.MARK_LATEST), anyList(), anyString(), anyString()))
                .willReturn(true);
        assertThat(store.markLatest(7L, "hash", Duration.ofMinutes(30))).isTrue();
        verify(redisTemplate).execute(RedisPasswordResetStore.MARK_LATEST,
                List.of("password_reset:token:hash", "password_reset:member:7"),
                String.valueOf(Duration.ofMinutes(30).toMillis()), "hash");
        assertThat(RedisPasswordResetStore.parse("7:2026-12-04T03:00:00.123456Z"))
                .isEqualTo(new PasswordResetEntry(7L, issuedAt));
    }

    @Test
    @DisplayName("꺼낼 때는 토큰 키와 회원 키를 스크립트 하나로 확인하고 지운다")
    void 꺼내기() {
        Instant issuedAt = Instant.parse("2026-12-04T03:00:00Z");
        String value = "7:" + issuedAt;
        given(valueOperations.get("password_reset:token:hash")).willReturn(value);
        given(redisTemplate.execute(eq(RedisPasswordResetStore.CONSUME), anyList(), anyString())).willReturn(value);

        assertThat(store.consume("hash")).contains(new PasswordResetEntry(7L, issuedAt));
        verify(redisTemplate).execute(RedisPasswordResetStore.CONSUME,
                List.of("password_reset:token:hash", "password_reset:member:7"), "hash");
    }

    @Test
    @DisplayName("스크립트가 거절하면(이미 썼거나 더 새 토큰이 있음) 빈 값")
    void 거절() {
        given(valueOperations.get("password_reset:token:hash")).willReturn("7:2026-12-04T03:00:00Z");
        given(redisTemplate.execute(eq(RedisPasswordResetStore.CONSUME), anyList(), anyString())).willReturn(null);

        assertThat(store.consume("hash")).isEmpty();
    }

    @Test
    @DisplayName("토큰 키가 없으면 스크립트를 부르지 않고 빈 값")
    @SuppressWarnings("unchecked")
    void 없는_토큰() {
        assertThat(store.consume("missing")).isEmpty();
        verify(redisTemplate, never()).execute(any(RedisScript.class), anyList(), any());
    }

    @Test
    @DisplayName("이메일 키에는 원문 대신 해시를 쓴다")
    void 이메일_가리기() {
        given(valueOperations.setIfAbsent(anyString(), eq("1"), any(Duration.class))).willReturn(true);
        store.startCooldown("a@test.com", Duration.ofMinutes(1));

        verify(valueOperations).setIfAbsent(org.mockito.ArgumentMatchers.argThat(
                key -> key.startsWith("password_reset:cooldown:") && !key.contains("a@test.com")),
                eq("1"), eq(Duration.ofMinutes(1)));
    }
}
