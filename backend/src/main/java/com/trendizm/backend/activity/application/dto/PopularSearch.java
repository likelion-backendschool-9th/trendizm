package com.trendizm.backend.activity.application.dto;

/**
 * 인기 검색어 하나(#194). 엔티티가 아니라 Redis 집계로 만들어 XxxResponse 이름을 쓰지 않는다. rank는 1부터.
 * change는 그 전 24시간 순위와 비교한 변화(올랐으면 +, 내렸으면 -, 같으면 0). 전에 순위에 없었으면 newEntry가 true이고 change는 0
 */
public record PopularSearch(int rank, String keyword, int change, boolean newEntry) {
}
