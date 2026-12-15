package com.trendizm.backend.activity.support;

import com.trendizm.backend.activity.application.port.out.external.SearchCounter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.stereotype.Component;

/**
 * 테스트용 인기 검색어 집계. 테스트 환경에는 Redis가 없어서 메모리에 시간·검색어별 방문자 집합을 둔다(HyperLogLog 대신 정확히 센다).
 * src/test의 @Component라 모든 @SpringBootTest에서 RedisSearchCounter 대신 쓰인다(@Primary). 테스트마다 clear()로 비운다
 */
@Primary
@Component
public class InMemorySearchCounter implements SearchCounter {

    /** 시간 → 검색어 → 방문자 */
    private final Map<String, Map<String, Set<String>>> visitors = new ConcurrentHashMap<>();

    /** true면 조회가 Redis 장애처럼 예외를 던진다 */
    private volatile boolean failReads;
    /** 조회할 때마다 먼저 부른다. 테스트가 조회 중인 상태를 만들 때 쓴다(예: 다시 계산하는 중에 다른 요청 보내기) */
    private volatile Runnable beforeRead = () -> { };

    public void clear() {
        visitors.clear();
        failReads = false;
        beforeRead = () -> { };
    }

    public void beforeRead(Runnable hook) {
        beforeRead = hook;
    }

    public void failReads(boolean fail) {
        failReads = fail;
    }

    private void checkReadable() {
        beforeRead.run();
        if (failReads) {
            throw new RedisConnectionFailureException("테스트: 조회 실패");
        }
    }

    @Override
    public void add(String hour, String keyword, String visitor) {
        visitors.computeIfAbsent(hour, key -> new ConcurrentHashMap<>())
                .computeIfAbsent(keyword, key -> ConcurrentHashMap.newKeySet())
                .add(visitor);
    }

    @Override
    public List<String> candidates(List<String> hours, int limit) {
        checkReadable();
        Map<String, Integer> scores = new HashMap<>();
        for (String hour : hours) {
            visitors.getOrDefault(hour, Map.of()).forEach((keyword, set) -> scores.merge(keyword, set.size(), Integer::sum));
        }
        return scores.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(limit)
                .map(Map.Entry::getKey)
                .toList();
    }

    @Override
    public Map<String, Long> countVisitors(List<String> hours, List<String> keywords) {
        checkReadable();
        Map<String, Long> counts = new HashMap<>();
        for (String keyword : keywords) {
            Set<String> union = new HashSet<>();
            for (String hour : hours) {
                union.addAll(visitors.getOrDefault(hour, Map.of()).getOrDefault(keyword, Set.of()));
            }
            counts.put(keyword, (long) union.size());
        }
        return counts;
    }
}
