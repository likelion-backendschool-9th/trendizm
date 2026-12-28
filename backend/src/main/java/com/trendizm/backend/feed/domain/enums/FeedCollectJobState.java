package com.trendizm.backend.feed.domain.enums;

/**
 * 피드 수집 작업 한 번의 진행 상태 (GET /api/admin/feeds/status). DB에 저장하지 않는다. 진행 중의 단계는 FeedCollectStage다.
 * 작업 상태는 서버 메모리에만 있어서 서버를 다시 켜면 IDLE로 돌아간다.
 * 플랫폼별 수집 설정 테이블 feed_collect_statuses(FeedCollectStatus)와는 관계없다.
 */
public enum FeedCollectJobState {

    /** 서버를 켠 뒤 아직 실행하지 않음 */
    IDLE("실행 전"),
    /** 파이프라인을 실행하거나 결과를 저장하는 중 */
    RUNNING("진행 중"),
    /** 파이프라인 결과(feed.csv)를 모두 처리함 */
    COMPLETED("완료"),
    /** 끝까지 처리하지 못하고 멈춤(서버 종료). 그때까지 저장한 피드는 남아 있다 */
    STOPPED("중단"),
    /** 파이프라인 실패나 예상하지 못한 오류로 멈춤. 그때까지 저장한 피드는 남아 있다 */
    FAILED("오류");

    private final String label;

    FeedCollectJobState(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 작업이 아직 끝나지 않았으면 true. 이때는 새로 시작할 수 없다 */
    public boolean isActive() {
        return this == RUNNING;
    }
}
