package com.trendizm.backend.feed.domain.enums;

/**
 * 피드 영상 형식 (feeds.format). 피드 수집 파이프라인(python/feed/feed_pipeline.py)이 정한다.
 * 세로 영상(높이 > 너비)이면서 3분(180초) 이하면 SHORT, 아니면 LONG. 가로세로나 길이를 모르면 LONG이다.
 */
public enum FeedFormat {

    SHORT("숏폼"),
    LONG("롱폼");

    private final String label;

    FeedFormat(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
