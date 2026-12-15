package com.trendizm.backend.feed.adapter.in.web;

import com.trendizm.backend.feed.application.dto.FeedsCategoriesResponse;
import com.trendizm.backend.feed.application.dto.FeedsResponse;
import com.trendizm.backend.feed.application.exception.FeedErrorCode;
import com.trendizm.backend.feed.application.port.FeedClickService;
import com.trendizm.backend.feed.application.port.FeedService;
import com.trendizm.backend.feed.application.port.FeedType;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.validation.TextPattern;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.LinkedHashSet;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 트렌드 피드. 목록(GET /api/feeds)과 플랫폼 목록(GET /api/feeds/categories)은 로그인 없이 허용하고,
 * 클릭 기록(POST)은 로그인이 필요하다 (auth/adapter/out/security/SecurityConfig).
 * 회원 클러스터 검색·설정(/api/feeds/clusters)은 UserClusterController가 맡는다.
 * 로그인 여부와 누른 피드에 따라 보여 주는 피드가 다르다(FeedService 주석).
 * 피드는 관리자 피드 수집(FeedAdminController, POST /api/admin/feeds)으로만 만든다.
 */
@RestController
@RequestMapping("/api/feeds")
@RequiredArgsConstructor
public class FeedController {

    /** 비로그인 요청이면 principal이 문자열 "anonymousUser"라서 null로 바꾼다 */
    private static final String OPTIONAL_USER_ID = "#this == 'anonymousUser' ? null : id";

    /** 한 번에 거를 수 있는 클러스터 수. 피드 화면의 칩(키워드 목록, 최대 30개)보다 크지 않으면 된다 */
    private static final int MAX_CLUSTER_FILTER = 30;

    private final FeedService feedService;
    private final FeedClickService feedClickService;

    /**
     * 피드 목록(커서 방식). 처음에는 cursor 없이 부르고, 다음은 응답의 nextCursor를 cursor로 넘긴다. nextCursor가 null이면 끝이다.
     * type은 long(롱폼)·short(숏폼)이고, 없으면 둘 다 준다. 다음 페이지도 같은 type으로 부른다.
     * - 공개 클러스터가 하나도 없으면 503 FEED_NOT_OPEN(점검 중 안내)
     * - type이 long·short가 아니면 400 FEED_INVALID_TYPE
     * - cursor 형식이 틀리면 400 FEED_INVALID_CURSOR
     * cluster(클러스터 id, 여러 개면 cluster=1&cluster=2)를 넘기면 그 클러스터 중 하나라도 이어진 피드만 게시일 최신순으로 준다
     * (FeedService.getClusterFeeds). 다음 페이지도 같은 cluster로 부른다. 최대 MAX_CLUSTER_FILTER개.
     */
    @GetMapping
    public FeedsResponse getFeeds(
            @AuthenticationPrincipal(expression = OPTIONAL_USER_ID) Long viewerId,
            @RequestParam(required = false) String type,
            @RequestParam(required = false)
            @Size(max = 100, message = "cursor는 100자 이하여야 합니다.")
            @Pattern(regexp = TextPattern.NO_CONTROL, message = "cursor에 쓸 수 없는 문자가 들어 있습니다.") String cursor,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 100, message = "size는 100 이하여야 합니다.") int size,
            @RequestParam(name = "cluster", required = false)
            @Size(max = MAX_CLUSTER_FILTER, message = "cluster는 " + MAX_CLUSTER_FILTER + "개 이하여야 합니다.")
            List<@Positive(message = "cluster는 1 이상이어야 합니다.") Long> clusterIds) {
        FeedType parsedType = type == null ? null : FeedType.fromSlug(type.strip())
                .orElseThrow(() -> new BusinessException(FeedErrorCode.FEED_INVALID_TYPE));
        if (clusterIds == null || clusterIds.isEmpty()) {
            return feedService.getFeeds(viewerId, parsedType, cursor, size);
        }
        return feedService.getClusterFeeds(viewerId, parsedType, new LinkedHashSet<>(clusterIds), cursor, size);
    }

    /**
     * 피드 플랫폼 목록(로그인 없이 허용). 피드의 platform 값(slug)과 화면에 보여 줄 이름(label)이다.
     * 예: [{ "slug": "youtube", "label": "YouTube" }, ...]
     */
    @GetMapping("/categories")
    public List<FeedsCategoriesResponse> getCategories() {
        return feedService.getCategories();
    }

    /**
     * 피드를 눌렀다(로그인 필요). 본문은 없고 204다. 누를 때마다 부른다. 같은 피드를 2초 안에 다시 누르면 세지 않는다.
     * 서버는 모아 두었다가 5분 동안 클릭이 없거나 피드 페이지에 새로 들어오면 한 번에 반영한다(FeedClickService).
     * 없는 피드나 숨긴 피드도 오류 없이 받는다(반영할 때 뺀다)
     */
    @PostMapping("/{feedId}/clicks")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void recordClick(
            @PathVariable @Positive(message = "feedId는 1 이상이어야 합니다.") Long feedId,
            @AuthenticationPrincipal(expression = "id") Long userId) {
        feedClickService.recordClick(userId, feedId);
    }
}
