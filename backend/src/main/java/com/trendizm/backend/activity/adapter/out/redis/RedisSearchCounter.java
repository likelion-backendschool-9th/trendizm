package com.trendizm.backend.activity.adapter.out.redis;

import com.trendizm.backend.activity.application.port.out.SearchCounter;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;
import org.springframework.stereotype.Component;

/**
 * 인기 검색어 집계(Redis). 시간마다 키 두 개를 둔다.
 * - search:visitors:{시간}:{검색어} (HyperLogLog): 그 시간에 그 검색어를 검색한 방문자. 고유 방문자 수만 남고 방문자 값은 꺼낼 수 없다
 * - search:keywords:{시간} (정렬 집합): 검색어별로 그 시간에 새로 센 방문자 수. 후보를 고를 때 쓴다
 *   HyperLogLog에 새 방문자가 들어갔을 때만 1 올려서, 한 사람이 반복 검색해도 후보 점수가 오르지 않는다
 * 키는 이틀(49시간)이 지나면 저절로 지워진다(지금 24시간 + 그 전 24시간 비교). 후보 집합은 시간마다 점수 상위 1,000개만 남긴다.
 * Redis에 문제가 있으면 세지 않고 빈 결과를 준다
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisSearchCounter implements SearchCounter {

    static final Duration TTL = Duration.ofHours(49);
    /** 시간마다 남기는 후보 검색어 수. 아무 말이나 계속 검색해도 후보 집합이 끝없이 커지지 않게 점수 낮은 것부터 지운다 */
    static final int MAX_KEYWORDS_PER_HOUR = 1000;

    private final StringRedisTemplate redisTemplate;

    static String visitorsKey(String hour, String keyword) {
        return "search:visitors:" + hour + ":" + keyword;
    }

    static String keywordsKey(String hour) {
        return "search:keywords:" + hour;
    }

    @Override
    public void add(String hour, String keyword, String visitor) {
        try {
            String visitors = visitorsKey(hour, keyword);
            Long added = redisTemplate.opsForHyperLogLog().add(visitors, visitor);
            redisTemplate.expire(visitors, TTL);
            if (added != null && added > 0) {
                String keywords = keywordsKey(hour);
                redisTemplate.opsForZSet().incrementScore(keywords, keyword, 1);
                // 점수 낮은 순으로 정렬돼 있어, 1,000번째보다 낮은 것을 지우면 상위 1,000개가 남는다
                redisTemplate.opsForZSet().removeRange(keywords, 0, -MAX_KEYWORDS_PER_HOUR - 1);
                redisTemplate.expire(keywords, TTL);
            }
        } catch (DataAccessException e) {
            log.warn("인기 검색어 집계 실패 keyword={}: {}", keyword, e.getMessage());
        }
    }

    /** 시간마다의 점수를 더해 큰 순으로 고른다. 시간 키가 24개라 각각 읽어 메모리에서 더한다 */
    @Override
    public List<String> candidates(List<String> hours, int limit) {
        try {
            Map<String, Double> scores = new HashMap<>();
            for (String hour : hours) {
                Set<TypedTuple<String>> tuples = redisTemplate.opsForZSet().rangeWithScores(keywordsKey(hour), 0, -1);
                if (tuples == null) {
                    continue;
                }
                for (TypedTuple<String> tuple : tuples) {
                    if (tuple.getValue() != null && tuple.getScore() != null) {
                        scores.merge(tuple.getValue(), tuple.getScore(), Double::sum);
                    }
                }
            }
            return scores.entrySet().stream()
                    .sorted(Map.Entry.<String, Double>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                    .limit(limit)
                    .map(Map.Entry::getKey)
                    .toList();
        } catch (DataAccessException e) {
            log.warn("인기 검색어 후보 조회 실패: {}", e.getMessage());
            return List.of();
        }
    }

    /** 검색어마다 그 시간들의 HyperLogLog를 합쳐 센다(PFCOUNT 여러 키 = 합집합 크기) */
    @Override
    public Map<String, Long> countVisitors(List<String> hours, List<String> keywords) {
        Map<String, Long> counts = new HashMap<>();
        try {
            for (String keyword : keywords) {
                String[] keys = hours.stream().map(hour -> visitorsKey(hour, keyword)).toArray(String[]::new);
                Long count = redisTemplate.opsForHyperLogLog().size(keys);
                counts.put(keyword, count == null ? 0L : count);
            }
        } catch (DataAccessException e) {
            log.warn("인기 검색어 방문자 수 조회 실패: {}", e.getMessage());
            return Map.of();
        }
        return counts;
    }
}
