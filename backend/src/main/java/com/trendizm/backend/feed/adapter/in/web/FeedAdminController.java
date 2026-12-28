package com.trendizm.backend.feed.adapter.in.web;

import com.trendizm.backend.feed.adapter.in.web.dto.ClusterBulkFilterRequest;
import com.trendizm.backend.feed.adapter.in.web.dto.ClusterIdsRequest;
import com.trendizm.backend.feed.application.dto.AdminFeedsClustersCloseAllResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsClustersCloseResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsClustersOpenAllResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsClustersOpenResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsClustersResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsThumbnailsCleanupResponse;
import com.trendizm.backend.feed.application.port.ClusterService;
import com.trendizm.backend.feed.application.port.FeedCollectService;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.global.validation.TextPattern;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 트렌드 피드 관리 (관리자). /api/admin/**은 ADMIN만 쓸 수 있다 (auth/adapter/out/security/SecurityConfig).
 * 브라우저는 Next 서버(BFF)를 거쳐 부른다.
 */
@RestController
@RequestMapping("/api/admin/feeds")
@RequiredArgsConstructor
public class FeedAdminController {

    private final FeedCollectService feedCollectService;
    private final ClusterService clusterService;

    /**
     * 피드 수집을 시작한다. 본문은 없다. 순위 링크 중 아직 피드에 없는 영상을 피드 수집 파이프라인(python/feed/feed_pipeline.py)으로
     * 분석해 피드와 클러스터로 저장한다. 몇 시간 걸릴 수 있어서 작업은 서버에서 따로 돌고, 이 요청은 시작 직후 상태를 202로 준다.
     * 진행 상황은 GET /api/admin/feeds/status(SSE)로 본다.
     * - 작업이 이미 실행 중이면 409 FEED_COLLECT_RUNNING
     */
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public AdminFeedsResponse.Collect startCollect() {
        return feedCollectService.startCollect();
    }

    /**
     * 피드 수집의 로그와 상태 (SSE). 연결하면 지금까지의 로그와 상태를 먼저 보내고, 이후 바뀔 때마다 보낸다.
     * - log: 파이프라인 로그 { "lines": [{ "stage", "at", "text" }] }. 연결마다 처음부터 보내므로 화면은 새로 연결하면 로그를 비운다
     * - status: 지금 상태(AdminFeedsStatusResponse). 서버를 켠 뒤 실행한 적이 없으면 state가 IDLE이다.
     *   RUNNING이 아닌 상태를 보내면 서버가 연결을 닫는다. 마지막으로 받은 state가 RUNNING인데 닫혔으면 끊긴 것이고,
     *   수집은 서버에서 계속 돌고 있을 수 있으니 다시 연결한다
     * - evicted: 연결이 너무 많아 밀려났거나 새로 받지 못했다. 서버가 연결을 닫고, 화면은 자동으로 다시 연결하지 않는다
     * 헤더는 알림 SSE(NotificationController)와 같다. 중간의 nginx와 Next(BFF)가 응답을 모아 두지 않게 한다.
     */
    @GetMapping(value = "/status", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> subscribeCollectStatus() {
        SseEmitter emitter = feedCollectService.subscribeCollectStatus();
        return ResponseEntity.ok()
                .header("X-Accel-Buffering", "no")
                .header(HttpHeaders.CACHE_CONTROL, "no-cache, no-transform")
                .body(emitter);
    }

    /**
     * 테이블에 없는 피드 썸네일 파일. 썸네일 폴더(/images/feeds)의 파일 중 feeds.thumbnail(숨긴 피드 포함)에 없는 파일을 준다.
     * 지우지 않는다. 지우려면 같은 주소에 POST로 부른다.
     * - 피드 수집 중이면 409 FEED_COLLECT_RUNNING
     */
    @GetMapping("/thumbnails/cleanup")
    public AdminFeedsThumbnailsCleanupResponse findOrphanThumbnails() {
        return feedCollectService.findOrphanThumbnails();
    }

    /**
     * 피드 썸네일 정리. 썸네일 폴더(/images/feeds)에서 feeds.thumbnail에 없는 파일을 지운다(되돌릴 수 없다).
     * 본문은 없다. 지우는 파일은 같은 주소의 GET이 주는 파일과 같다.
     * - 피드 수집 중이면 409 FEED_COLLECT_RUNNING
     */
    @PostMapping("/thumbnails/cleanup")
    public AdminFeedsThumbnailsCleanupResponse.Cleanup cleanupThumbnails() {
        return feedCollectService.cleanupThumbnails();
    }

    /**
     * 클러스터 목록. 최근에 만든 것부터 50개씩, page는 0부터. 공개할 클러스터를 고를 때 쓴다.
     * 예: GET /api/admin/feeds/clusters?public=false&amp;query=방어&amp;page=0
     * - public: true면 공개, false면 비공개만. 없으면 모두
     * - query: 이름 일부(대소문자 무시). 없으면 모두
     * 항목마다 숨기지 않은 피드 수(feedCount)가 있다.
     */
    @GetMapping("/clusters")
    public PageResponse<AdminFeedsClustersResponse> getClusters(
            @RequestParam(name = "public", required = false) Boolean isPublic,
            @RequestParam(required = false)
            @Size(max = 50, message = "검색어는 50자 이하여야 합니다.")
            @Pattern(regexp = TextPattern.NO_CONTROL, message = "검색어에 쓸 수 없는 문자가 들어 있습니다.") String query,
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page가 너무 큽니다.") int page) {
        return clusterService.getClusters(isPublic, query, page);
    }

    /**
     * 클러스터를 공개로 바꾼다. 공개 피드 목록에 그 클러스터의 피드가 나온다. 바꾼 클러스터를 id 순으로 돌려준다.
     * 공개 클러스터가 하나도 없으면 피드 목록은 503 FEED_NOT_OPEN이다.
     * - 없는 클러스터 id가 있으면 400 FEED_CLUSTER_NOT_FOUND (아무것도 바꾸지 않는다)
     */
    @PostMapping("/clusters/open")
    public List<AdminFeedsClustersOpenResponse> openClusters(@Valid @RequestBody ClusterIdsRequest request) {
        return clusterService.openClusters(request.clusterIds());
    }

    /** 클러스터를 비공개로 바꾼다. 응답과 오류는 공개(/clusters/open)와 같다 */
    @PostMapping("/clusters/close")
    public List<AdminFeedsClustersCloseResponse> closeClusters(@Valid @RequestBody ClusterIdsRequest request) {
        return clusterService.closeClusters(request.clusterIds());
    }

    /**
     * 목록과 같은 조건에 맞는 클러스터 중 비공개인 것을 모두 공개로 바꾼다. 이미 공개인 것은 바꾸지 않는다.
     * 예: { "public": false, "query": "방어", "expectedTotal": 40 } → { "changed": 12 }
     * - 피드 수집 중이면 409 FEED_COLLECT_RUNNING. 수집이 만드는 새 클러스터까지 바뀌지 않게 한다
     * - expectedTotal(화면에서 본 전체 개수)이 지금 개수와 다르면 409 FEED_CLUSTER_LIST_CHANGED
     */
    @PostMapping("/clusters/open-all")
    public AdminFeedsClustersOpenAllResponse openAllClusters(@Valid @RequestBody ClusterBulkFilterRequest request) {
        return clusterService.openAll(request.isPublic(), request.query(), request.expectedTotal());
    }

    /** 목록과 같은 조건에 맞는 클러스터 중 공개인 것을 모두 비공개로 바꾼다. 응답은 공개(/clusters/open-all)와 같다 */
    @PostMapping("/clusters/close-all")
    public AdminFeedsClustersCloseAllResponse closeAllClusters(@Valid @RequestBody ClusterBulkFilterRequest request) {
        return clusterService.closeAll(request.isPublic(), request.query(), request.expectedTotal());
    }
}
