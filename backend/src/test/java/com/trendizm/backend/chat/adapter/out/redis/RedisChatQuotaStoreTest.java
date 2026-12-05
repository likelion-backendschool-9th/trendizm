package com.trendizm.backend.chat.adapter.out.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

/** 실제 Redis 없이 어떤 키와 값으로 부르는지 확인한다. 스크립트 자체는 Redis에서만 돌아서 여기서는 실행하지 않는다 */
class RedisChatQuotaStoreTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 2);
    private static final String COUNT_KEY = "chat:count:2026-12-02:7";

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private RedisChatQuotaStore store;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        store = new RedisChatQuotaStore(redisTemplate);
    }

    @Test
    @DisplayName("잠금은 없을 때만 만료 시간과 함께 저장하고, 풀 때는 내 token을 넘겨 확인한다")
    void 잠금() {
        given(valueOperations.setIfAbsent("chat:lock:7", "token", Duration.ofMinutes(3))).willReturn(true, false);

        assertThat(store.acquire(7L, "token", Duration.ofMinutes(3))).isTrue();
        assertThat(store.acquire(7L, "token", Duration.ofMinutes(3))).isFalse();
        store.release(7L, "token");

        verify(redisTemplate).execute(RedisChatQuotaStore.RELEASE, List.of("chat:lock:7"), "token");
    }

    @Test
    @DisplayName("질문 수는 날짜별 키로 세고 이틀 뒤 지운다. 스크립트가 1을 돌려줄 때만 쓴 것이다")
    void 하루_질문_수() {
        given(redisTemplate.execute(RedisChatQuotaStore.USE, List.of(COUNT_KEY), "30", "172800")).willReturn(1L, 0L);

        assertThat(store.use(7L, DAY, 30)).isTrue();
        assertThat(store.use(7L, DAY, 30)).isFalse();
        store.refund(7L, DAY);

        given(valueOperations.get(COUNT_KEY)).willReturn(null, "3");
        assertThat(store.used(7L, DAY)).isZero();
        assertThat(store.used(7L, DAY)).isEqualTo(3);

        verify(redisTemplate).execute(RedisChatQuotaStore.REFUND, List.of(COUNT_KEY));
    }

    @Test
    @DisplayName("서버 전체 호출 수는 회원 id 없이 날짜별 키로 세고, 호출 수만큼 한 번에 쓰고 돌려준다")
    void 서버_전체_호출_수() {
        given(redisTemplate.execute(RedisChatQuotaStore.USE_MANY, List.of("chat:global:2026-12-02"), "400", "172800", "2"))
                .willReturn(1L, 0L);

        assertThat(store.useGlobal(DAY, 400, 2)).isTrue();
        assertThat(store.useGlobal(DAY, 400, 2)).isFalse();
        store.refundGlobal(DAY, 1);

        verify(redisTemplate).execute(RedisChatQuotaStore.REFUND_MANY, List.of("chat:global:2026-12-02"), "1");
    }
}
