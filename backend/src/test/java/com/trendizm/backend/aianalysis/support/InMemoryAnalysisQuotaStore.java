package com.trendizm.backend.aianalysis.support;

import com.trendizm.backend.aianalysis.application.port.out.external.AnalysisQuotaStore;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 테스트용 AI 검토 하루 수. 테스트 환경에는 Redis가 없어서 메모리에 날짜별 수를 둔다 */
public class InMemoryAnalysisQuotaStore implements AnalysisQuotaStore {

    private final Map<LocalDate, Integer> counts = new ConcurrentHashMap<>();

    public void clear() {
        counts.clear();
    }

    public int used() {
        return counts.values().stream().mapToInt(Integer::intValue).sum();
    }

    @Override
    public synchronized boolean use(LocalDate day, int limit) {
        int used = counts.getOrDefault(day, 0);
        if (used >= limit) {
            return false;
        }
        counts.put(day, used + 1);
        return true;
    }

    @Override
    public synchronized void refund(LocalDate day) {
        counts.computeIfPresent(day, (key, used) -> Math.max(0, used - 1));
    }
}
