package com.trendizm.backend.feed.application.port.out.external;

/**
 * feed.csv clusters 칸의 요소 하나({"name": "방어회", "relevance": 95}). 값은 파일에 적힌 그대로이고,
 * 이름 정리와 연관도 범위(1~100) 검사는 서비스가 한다.
 */
public record FeedPipelineCluster(String name, int relevance) {
}
