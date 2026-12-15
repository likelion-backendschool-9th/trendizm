package com.trendizm.backend.feed.application.dto;

import java.util.List;

/**
 * 피드 목록 한 번 분량(커서 방식). 다음 분량은 nextCursor를 cursor로 넘겨 받는다. nextCursor가 null이면 더 없다.
 * 커서는 그대로 돌려주기만 한다. 형식은 바뀔 수 있으므로 화면에서 읽거나 만들지 않는다.
 */
public record FeedCursorPage(List<FeedResponse> content, String nextCursor) {
}
