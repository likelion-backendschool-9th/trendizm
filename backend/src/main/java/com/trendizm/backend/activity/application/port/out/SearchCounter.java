package com.trendizm.backend.activity.application.port.out;

import java.util.List;
import java.util.Map;

/**
 * 인기 검색어 집계(검색어별 고유 방문자 수). 구현체는 adapter/out/redis/RedisSearchCounter.
 * 시간(hour, 예: "2026120714") 단위로 센다. 누가 검색했는지는 남기지 않고 수만 센다.
 * 저장소에 문제가 있어도 예외를 던지지 않는다(검색이나 화면이 깨지지 않게). 그때 add는 세지 않고, 조회는 빈 결과를 준다
 */
public interface SearchCounter {

    /** 그 시간에 그 검색어를 검색한 방문자로 센다. 같은 시간·검색어·방문자는 한 번만 센다 */
    void add(String hour, String keyword, String visitor);

    /** hours 동안 많이 검색된 후보 검색어 최대 limit개(시간마다 센 고유 방문자 수의 합이 큰 순) */
    List<String> candidates(List<String> hours, int limit);

    /** keywords마다 hours 동안의 고유 방문자 수(여러 시간에 같은 방문자가 있어도 한 명) */
    Map<String, Long> countVisitors(List<String> hours, List<String> keywords);
}
