package com.trendizm.backend.ranking.domain.enums;

/**
 * 순위 링크 썸네일 갱신 작업의 상태 (GET /api/admin/rankings/snapshots-ranked). DB에 저장하지 않는다.
 * 작업 상태는 서버 메모리에만 있어서 서버를 다시 켜면 IDLE로 돌아간다.
 */
public enum ThumbnailRefreshState {

    /** 서버를 켠 뒤 아직 실행하지 않음 */
    IDLE("실행 전"),
    /** 파이프라인을 실행하거나 링크를 차례로 처리하는 중 */
    RUNNING("진행 중"),
    /** 대상 링크를 모두 처리함 */
    COMPLETED("완료"),
    /** 끝까지 처리하지 못하고 멈춤(서버 종료). 그때까지 받은 썸네일은 저장돼 있다 */
    STOPPED("중단"),
    /** 예상하지 못한 오류로 멈춤. 그때까지 받은 썸네일은 저장돼 있다 */
    FAILED("오류");

    private final String label;

    ThumbnailRefreshState(String label) {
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
