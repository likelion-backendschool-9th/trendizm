package com.trendizm.backend.activity.adapter.out.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.DefaultTypedTuple;
import org.springframework.data.redis.core.HyperLogLogOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;

/** 실제 Redis 없이 어떤 키로 부르는지와 장애 때의 동작을 확인한다 */
class RedisSearchCounterTest {

    private StringRedisTemplate redisTemplate;
    private HyperLogLogOperations<String, String> hll;
    private ZSetOperations<String, String> zset;
    private RedisSearchCounter counter;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        hll = mock(HyperLogLogOperations.class);
        zset = mock(ZSetOperations.class);
        given(redisTemplate.opsForHyperLogLog()).willReturn(hll);
        given(redisTemplate.opsForZSet()).willReturn(zset);
        counter = new RedisSearchCounter(redisTemplate);
    }

    @Test
    @DisplayName("새 방문자일 때만 후보 점수를 올리고(반복 검색은 올리지 않는다) 상위 1,000개만 남긴다. 두 키 모두 49시간 뒤 지운다")
    void 새_방문자만_점수() {
        given(hll.add("search:visitors:2026120714:럭키비키", "v:a")).willReturn(1L, 0L);

        counter.add("2026120714", "럭키비키", "v:a");
        counter.add("2026120714", "럭키비키", "v:a");

        verify(zset).incrementScore("search:keywords:2026120714", "럭키비키", 1);
        verify(zset).removeRange("search:keywords:2026120714", 0, -1001);
        verify(redisTemplate, atLeastOnce()).expire("search:visitors:2026120714:럭키비키", RedisSearchCounter.TTL);
        verify(redisTemplate).expire("search:keywords:2026120714", RedisSearchCounter.TTL);
    }

    @Test
    @DisplayName("후보는 시간마다의 점수를 더해 큰 순, 방문자 수는 그 시간들의 HyperLogLog를 합쳐 센다")
    void 후보와_방문자_수() {
        Set<TypedTuple<String>> first = new LinkedHashSet<>(List.of(new DefaultTypedTuple<>("럭키비키", 2.0), new DefaultTypedTuple<>("킹받네", 3.0)));
        Set<TypedTuple<String>> second = new LinkedHashSet<>(List.of(new DefaultTypedTuple<>("럭키비키", 2.0)));
        given(zset.rangeWithScores("search:keywords:h1", 0, -1)).willReturn(first);
        given(zset.rangeWithScores("search:keywords:h2", 0, -1)).willReturn(second);
        given(hll.size("search:visitors:h1:럭키비키", "search:visitors:h2:럭키비키")).willReturn(3L);

        assertThat(counter.candidates(List.of("h1", "h2"), 10)).containsExactly("럭키비키", "킹받네");
        assertThat(counter.countVisitors(List.of("h1", "h2"), List.of("럭키비키"))).containsEntry("럭키비키", 3L);
    }

    @Test
    @DisplayName("Redis에 연결하지 못하면 add는 예외 없이 세지 않고, 조회는 예외를 그대로 던진다(빈 결과와 구별)")
    void 레디스_장애() {
        given(hll.add(anyString(), any(String[].class))).willThrow(new RedisConnectionFailureException("연결 실패"));
        given(zset.rangeWithScores(anyString(), any(Long.class), any(Long.class)))
                .willThrow(new RedisConnectionFailureException("연결 실패"));

        counter.add("h1", "럭키비키", "v:a");
        verify(zset, never()).incrementScore(anyString(), anyString(), any(Double.class));
        assertThatThrownBy(() -> counter.candidates(List.of("h1"), 10)).isInstanceOf(RedisConnectionFailureException.class);
    }
}
