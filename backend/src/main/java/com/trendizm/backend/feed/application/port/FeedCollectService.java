package com.trendizm.backend.feed.application.port;

import com.trendizm.backend.feed.application.dto.AdminFeedsResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsStatusResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsThumbnailsCleanupResponse;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** 트렌드 피드 수집 (관리자). 작업은 서버에 하나만 돈다 */
public interface FeedCollectService {

    /**
     * 순위 링크 전부(RankingService.getAllLinks) 중 아직 피드에 없는 영상을 모아 피드로 저장하는 작업을 백그라운드에서 시작하고,
     * 시작 직후 상태를 준다. 영상 정보와 요소(클러스터)는 피드 수집 파이프라인(python/feed/feed_pipeline.py)이 만든다.
     * - 작업이 이미 실행 중이면 FEED_COLLECT_RUNNING(409)
     */
    AdminFeedsResponse.Collect startCollect();

    /** 지금 상태. 서버를 켠 뒤 실행한 적이 없으면 state가 IDLE이다 */
    AdminFeedsStatusResponse getCollectStatus();

    /**
     * 수집 로그와 상태를 실시간으로 받는 연결. 지금까지의 로그와 상태를 먼저 보내고, 수집이 끝나면 닫는다.
     * 수집 중이 아니면 마지막 수집의 로그와 상태만 보내고 닫는다
     */
    SseEmitter subscribeCollectStatus();

    /**
     * 피드 썸네일 폴더(/images/feeds)에서 feeds.thumbnail(파일명)에 없는 파일을 찾는다. 지우지 않는다.
     * 숨긴 피드의 썸네일도 쓰이는 파일로 본다.
     * - 피드 수집 중이면 FEED_COLLECT_RUNNING(409). 수집은 썸네일을 먼저 복사하고 피드를 저장해서, 그 사이의 파일이 대상에 섞인다
     */
    AdminFeedsThumbnailsCleanupResponse findOrphanThumbnails();

    /**
     * findOrphanThumbnails가 찾는 파일을 지운다. 지운 파일과 지우지 못한 파일을 준다.
     * - 피드 수집 중이면 FEED_COLLECT_RUNNING(409). 정리하는 동안에는 수집을 시작하지 않는다(정리가 끝날 때까지 기다린다)
     */
    AdminFeedsThumbnailsCleanupResponse.Cleanup cleanupThumbnails();
}
