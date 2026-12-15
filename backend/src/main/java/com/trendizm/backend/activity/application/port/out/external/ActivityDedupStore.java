package com.trendizm.backend.activity.application.port.out.external;

import java.time.Duration;

/** 같은 기록을 짧은 시간에 여러 번 남기지 않게 하는 표시. 구현체는 adapter/out/redis/RedisActivityDedupStore */
public interface ActivityDedupStore {

    /** key를 ttl 동안 처음 본 것이면 true. 저장소에 문제가 있으면 true(기록은 남긴다) */
    boolean firstWithin(String key, Duration ttl);
}
