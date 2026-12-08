package com.trendizm.backend.feed.application.dto;

import com.trendizm.backend.feed.domain.enums.FeedCollectJobState;
import java.time.Instant;
import java.util.List;

/**
 * 피드 수집 작업의 상태 (POST /api/admin/feeds, GET /api/admin/feeds/status). 작업은 서버에 하나만 돈다.
 * 대상 고르기
 * - linkCount: 순위 링크 전부의 수
 * - unsupportedCount: 영상 게시물 주소가 아니라 뺀 링크 수(Threads, 프로필 주소, 짧은 주소 등)
 * - alreadyCollectedCount: 이미 피드에 있어서 뺀 영상 수
 * - targetCount: 파이프라인에 넘긴 영상 수. 같은 영상이 여러 링크에 걸려 있으면 하나로 센다
 * 파이프라인
 * - analyzedCount: 파이프라인이 처리를 마친 영상 수(실패 포함). targetCount까지 오르면 결과를 저장하기 시작한다
 * - pipelineErrorCount: 파이프라인이 처리하지 못한 영상 수(비공개·삭제·사진 게시물·받기 실패·분석 실패 등).
 *   이유는 결과 폴더(folder)의 errors.json에 있다
 * - folder: 결과 폴더 이름(feeds_YYYYMMDD_HHmmSS). 파이프라인이 끝나기 전에는 null
 * 저장
 * - rowCount: feed.csv의 줄 수. createdCount(새 피드) + skippedCount(그 사이 이미 저장된 영상) + failedCount(값이 틀림)와 같다
 * - clusterCreatedCount: 새로 만든 클러스터 수
 * - thumbnailMissingCount: 저장한 피드 중 썸네일이 없는 수(파이프라인이 받지 못했거나 이미지가 아님)
 * - message: RUNNING이면 지금 단계, STOPPED·FAILED면 멈춘 이유, COMPLETED면 요약. 없으면 null
 * - failed: 저장하지 못한 줄과 이유
 * 엔티티 하나로 만드는 응답이 아니라서 XxxResponse.from(entity) 규칙(ArchitectureTest) 대상이 아니도록 이름을 Response로 끝내지 않는다.
 */
public record FeedCollectProgress(
        FeedCollectJobState state,
        Instant startedAt,
        Instant finishedAt,
        int linkCount,
        int unsupportedCount,
        int alreadyCollectedCount,
        int targetCount,
        int analyzedCount,
        int pipelineErrorCount,
        String folder,
        int rowCount,
        int createdCount,
        int skippedCount,
        int failedCount,
        int clusterCreatedCount,
        int thumbnailMissingCount,
        String message,
        List<FailedRow> failed
) {

    /** 서버를 켠 뒤 아직 실행하지 않은 상태 */
    public static FeedCollectProgress idle() {
        return new FeedCollectProgress(FeedCollectJobState.IDLE, null, null, 0, 0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0,
                null, List.of());
    }

    /** 저장하지 못한 feed.csv 줄. line은 파일의 줄 번호, platform·externalId는 그 줄의 값 그대로다 */
    public record FailedRow(int line, String platform, String externalId, String reason) {
    }
}
