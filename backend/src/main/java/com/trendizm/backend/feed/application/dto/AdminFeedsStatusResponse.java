package com.trendizm.backend.feed.application.dto;

import com.trendizm.backend.feed.domain.enums.FeedCollectJobState;
import com.trendizm.backend.feed.domain.enums.FeedCollectStage;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import java.time.Instant;
import java.util.List;

/**
 * 피드 수집 작업의 상태 (POST /api/admin/feeds, GET /api/admin/feeds/status의 status 이벤트). 작업은 서버에 하나만 돈다.
 * - stages: 지금까지 시작한 단계와 시각. 마지막 단계의 finishedAt이 null이면 그 단계가 진행 중이다.
 *   FAILED·STOPPED면 마지막 단계에서 멈춘 것이다
 * 대상 고르기
 * - linkCount: 순위 링크 전부의 수
 * - unsupportedCount: 영상 게시물 주소가 아니라 뺀 링크 수(Threads, 프로필 주소, 짧은 주소 등)
 * - alreadyCollectedCount: 이미 피드에 있어서 뺀 영상 수
 * - targetCount: 파이프라인에 넘긴 영상 수. 같은 영상이 여러 링크에 걸려 있으면 하나로 센다
 * - targetPlatforms: targetCount를 플랫폼별로 나눈 수. 0건인 플랫폼은 없다
 * 파이프라인
 * - readyCount: 영상 정보를 받아 분석할 영상 수. METADATA 단계가 끝날 때 한 번에 정해지고, 그 전에는 0이다
 * - analyzedCount: 파이프라인이 처리를 마친 영상 수(실패 포함). targetCount까지 오르면 결과를 저장하기 시작한다.
 *   정보를 받지 못한 영상(targetCount - readyCount)도 세므로, ANALYZE 단계에서 분석한 수는 그만큼 뺀 값이다
 * - pipelineErrorCount: 파이프라인이 처리하지 못한 영상 수(비공개·삭제·사진 게시물·받기 실패·분석 실패 등).
 *   영상별 이유는 결과 폴더(folder)의 errors.json에 있다
 * - pipelineErrorReasons: pipelineErrorCount를 이유별로 묶은 수. 많은 순으로 일부만 준다(FeedCollectServiceImpl.MAX_ERROR_REASONS_SHOWN)
 * - folder: 결과 폴더 이름(feeds_YYYYMMDD_HHmmSS). 파이프라인이 끝나기 전에는 null
 * 저장
 * - rowCount: feed.csv의 줄 수. createdCount(새 피드) + skippedCount(그 사이 이미 저장된 영상) + failedCount(값이 틀림)와 같다
 * - clusterCreatedCount: 새로 만든 클러스터 수
 * - thumbnailMissingCount: 저장한 피드 중 썸네일이 없는 수(파이프라인이 받지 못했거나 이미지가 아님)
 * - message: RUNNING이면 지금 단계, STOPPED·FAILED면 멈춘 이유, COMPLETED면 요약. 없으면 null
 * - failed: 저장하지 못한 줄과 이유
 * 엔티티를 참조하지 않는 묶음 응답이라 from(entity) 없이 생성자로 만든다.
 */
public record AdminFeedsStatusResponse(
        FeedCollectJobState state,
        Instant startedAt,
        Instant finishedAt,
        int linkCount,
        int unsupportedCount,
        int alreadyCollectedCount,
        int targetCount,
        List<PlatformCount> targetPlatforms,
        int readyCount,
        int analyzedCount,
        int pipelineErrorCount,
        List<ErrorReason> pipelineErrorReasons,
        String folder,
        int rowCount,
        int createdCount,
        int skippedCount,
        int failedCount,
        int clusterCreatedCount,
        int thumbnailMissingCount,
        String message,
        List<FailedRow> failed,
        List<StageTime> stages
) {

    /** 서버를 켠 뒤 아직 실행하지 않은 상태 */
    public static AdminFeedsStatusResponse idle() {
        return new AdminFeedsStatusResponse(FeedCollectJobState.IDLE, null, null, 0, 0, 0, 0, List.of(), 0, 0, 0,
                List.of(), null, 0, 0, 0, 0, 0, 0, null, List.of(), List.of());
    }

    /** 저장하지 못한 feed.csv 줄. line은 파일의 줄 번호, platform·externalId는 그 줄의 값 그대로다 */
    public record FailedRow(int line, String platform, String externalId, String reason) {
    }

    /** 플랫폼 하나의 대상 영상 수 */
    public record PlatformCount(FeedPlatform platform, int count) {
    }

    /** 파이프라인이 영상을 처리하지 못한 이유와 그 수. reason은 파이프라인이 낸 문구 그대로다 */
    public record ErrorReason(FeedCollectStage stage, String reason, int count) {
    }

    /** 단계 하나의 시작·끝 시각. 진행 중이면 finishedAt이 null */
    public record StageTime(FeedCollectStage stage, Instant startedAt, Instant finishedAt) {
    }

    /** log 이벤트. 앞서 보낸 줄에 이어지는 줄들이다 */
    public record Log(List<LogLine> lines) {
    }

    /** 파이프라인이 낸 로그 한 줄. text는 고치지 않은 원문이고, stage·at은 백엔드가 그 줄을 받았을 때의 단계와 시각이다 */
    public record LogLine(FeedCollectStage stage, Instant at, String text) {
    }
}
