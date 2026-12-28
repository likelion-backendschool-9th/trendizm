package com.trendizm.backend.feed.domain.enums;

/**
 * 피드 수집 작업의 단계 (GET /api/admin/feeds/status). 선언한 순서대로 진행한다. DB에 저장하지 않는다.
 */
public enum FeedCollectStage {

    /** 순위 링크에서 아직 피드에 없는 영상을 고르는 중 */
    SELECT("대상 고르기"),
    /** 파이프라인이 플랫폼에서 영상 정보를 받는 중 */
    METADATA("영상 정보 모으기"),
    /** 파이프라인이 정보를 받은 영상을 Gemini로 분석하는 중 */
    ANALYZE("Gemini 분석"),
    /** 파이프라인 결과(feed.csv)를 피드로 저장하는 중 */
    SAVE("피드에 저장");

    private final String label;

    FeedCollectStage(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
