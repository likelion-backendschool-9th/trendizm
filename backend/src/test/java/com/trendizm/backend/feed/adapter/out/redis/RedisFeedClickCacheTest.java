package com.trendizm.backend.feed.adapter.out.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.trendizm.backend.feed.application.port.out.external.CachedFeedClick;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.RedisScript;

/** 실제 Redis 없이 어떤 키와 값으로 부르는지, 결과를 어떻게 읽는지 확인한다. 스크립트 동작은 실제 Redis에서 따로 확인한다 */
class RedisFeedClickCacheTest {

    private static final Instant AT = Instant.ofEpochMilli(1_765_065_600_000L);
    private static final List<String> USER_KEYS = List.of("feed:click:count:7", "feed:click:last:7", "feed:click:active");

    private StringRedisTemplate redisTemplate;
    private ZSetOperations<String, String> zSetOperations;
    private RedisFeedClickCache cache;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        zSetOperations = mock(ZSetOperations.class);
        given(redisTemplate.opsForZSet()).willReturn(zSetOperations);
        cache = new RedisFeedClickCache(redisTemplate);
    }

    @Test
    @DisplayName("클릭은 debounce·횟수·피드 시각·회원 시각 키와 피드 id, 회원 id, 시각(ms), debounce(ms), 최대 피드 수, 보관 기간(초)으로 저장한다. 1이면 센 것이다")
    void 클릭_저장() {
        given(redisTemplate.execute(RedisFeedClickCache.RECORD,
                List.of("feed:click:debounce:7:3", "feed:click:count:7", "feed:click:last:7", "feed:click:active"),
                "3", "7", "1765065600000", "2000", "200", "604800")).willReturn(1L, 0L);

        assertThat(cache.record(7L, 3L, AT, Duration.ofSeconds(2), 200)).isTrue();
        assertThat(cache.record(7L, 3L, AT, Duration.ofSeconds(2), 200)).isFalse();
    }

    @Test
    @DisplayName("떠난 회원은 마지막 클릭 시각이 기준 이하인 회원을 오래된 순으로 limit명까지 찾는다")
    void 떠난_회원() {
        given(zSetOperations.rangeByScore("feed:click:active", Double.NEGATIVE_INFINITY, 1_765_065_600_000d, 0, 500))
                .willReturn(new LinkedHashSet<>(List.of("7", "8")));

        assertThat(cache.findIdleUserIds(AT, 500)).containsExactly(7L, 8L);
    }

    @Test
    @DisplayName("꺼낸 값 [피드 id, 횟수, 시각, ...]을 클릭으로 읽는다. 떠났는지 확인하지 않으면 기준 시각을 빈 글자로 넘긴다")
    void 꺼내기() {
        given(redisTemplate.execute(RedisFeedClickCache.TAKE, USER_KEYS, "7", "1765065600000"))
                .willReturn(List.of("3", "2", "1765065599000", "4", "1", "1.7650656e12"));
        given(redisTemplate.execute(RedisFeedClickCache.TAKE, USER_KEYS, "7", "")).willReturn(List.of());

        assertThat(cache.take(7L, AT)).containsExactly(
                new CachedFeedClick(3L, 2, Instant.ofEpochMilli(1_765_065_599_000L)),
                new CachedFeedClick(4L, 1, AT));
        assertThat(cache.take(7L, null)).isEmpty();
    }

    @Test
    @DisplayName("되돌릴 때는 회원 id, 보관 기간, [피드 id, 횟수, 시각, ...]을 넘긴다. 되돌릴 클릭이 없으면 부르지 않는다")
    void 되돌리기() {
        cache.restore(7L, List.of());
        verifyNoInteractions(redisTemplate);

        cache.restore(7L, List.of(new CachedFeedClick(3L, 2, AT), new CachedFeedClick(4L, 1, AT.plusMillis(5))));

        verify(redisTemplate).execute(RedisFeedClickCache.RESTORE, USER_KEYS,
                "7", "604800", "3", "2", "1765065600000", "4", "1", "1765065600005");
    }

    @Test
    @SuppressWarnings("unchecked")
    @DisplayName("Redis에 연결하지 못하면 예외를 던지지 않는다. 클릭은 세지 않고, 찾기·꺼내기는 빈 목록이다")
    void 레디스_장애() {
        RedisConnectionFailureException down = new RedisConnectionFailureException("연결 실패");
        given(redisTemplate.execute(any(RedisScript.class), anyList(), any(Object[].class))).willThrow(down);
        given(zSetOperations.rangeByScore(anyString(), anyDouble(), anyDouble(), anyLong(), anyLong()))
                .willThrow(down);

        assertThat(cache.record(7L, 3L, AT, Duration.ofSeconds(2), 200)).isFalse();
        assertThat(cache.findIdleUserIds(AT, 500)).isEmpty();
        assertThat(cache.take(7L, AT)).isEmpty();
        cache.restore(7L, List.of(new CachedFeedClick(3L, 2, AT)));
    }
}
