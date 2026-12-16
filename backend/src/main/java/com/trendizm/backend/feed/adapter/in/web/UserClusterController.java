package com.trendizm.backend.feed.adapter.in.web;

import com.trendizm.backend.feed.adapter.in.web.dto.UserClustersRequest;
import com.trendizm.backend.feed.application.dto.FeedsClustersMeResponse;
import com.trendizm.backend.feed.application.dto.FeedsClustersPreviewResponse;
import com.trendizm.backend.feed.application.dto.FeedsClustersResponse;
import com.trendizm.backend.feed.application.port.UserClusterService;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.global.validation.TextPattern;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원의 알고리즘 클러스터 검색과 설정. 키워드 목록(GET /preview)만 빼고 로그인이 필요하다(SecurityConfig).
 * 클러스터 설정 화면(/mypage/clusters)과 피드 화면의 키워드 목록이 쓴다. 설정한 뒤 피드를 누르면 클릭으로 다시 계산해 덮어쓴다
 * (UserClusterService 주석).
 */
@RestController
@RequestMapping("/api/feeds/clusters")
@RequiredArgsConstructor
public class UserClusterController {

    /** 비로그인 요청이면 principal이 문자열 "anonymousUser"라서 null로 바꾼다(FeedController와 같다) */
    private static final String OPTIONAL_USER_ID = "#this == 'anonymousUser' ? null : id";

    private final UserClusterService userClusterService;

    /** 공개 클러스터 검색. 이름에 q가 들어간 것(대소문자 무시), 최근에 만든 것부터 50개씩 */
    @GetMapping
    public PageResponse<FeedsClustersResponse> searchClusters(
            @RequestParam
            @NotBlank(message = "검색어를 입력해 주세요.")
            @Size(max = 50, message = "검색어는 50자 이하여야 합니다.")
            @Pattern(regexp = TextPattern.NO_CONTROL, message = "검색어에 쓸 수 없는 문자가 들어 있습니다.") String q,
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page가 너무 큽니다.") int page) {
        return userClusterService.searchClusters(q, page);
    }

    /**
     * 피드 화면의 키워드 목록(로그인 없이도 허용). 최대 30개.
     * 로그인 회원은 내 클러스터(연관도 순, mine true)를 먼저 넣고, 남는 자리는 공개 피드가 많이 이어진 공개 클러스터로 채운다
     * (mine false, 비로그인이면 null). 이은 공개 피드가 없는 클러스터는 어느 쪽에도 나오지 않는다
     */
    @GetMapping("/preview")
    public List<FeedsClustersPreviewResponse> getPreviewClusters(
            @AuthenticationPrincipal(expression = OPTIONAL_USER_ID) Long viewerId) {
        return userClusterService.getPreviewClusters(viewerId);
    }

    /** 내 클러스터. 연관도 높은 순 */
    @GetMapping("/me")
    public List<FeedsClustersMeResponse> getMyClusters(@AuthenticationPrincipal(expression = "id") Long userId) {
        return userClusterService.getMyClusters(userId);
    }

    /**
     * 내 클러스터를 보낸 목록으로 바꾸고(적용), 바꾼 목록을 돌려준다.
     * 새로 넣는 클러스터가 없거나 공개 클러스터가 아니면 400 FEED_CLUSTER_NOT_FOUND이고 아무것도 바꾸지 않는다
     */
    @PutMapping("/me")
    public List<FeedsClustersMeResponse> replaceMyClusters(@AuthenticationPrincipal(expression = "id") Long userId,
                                                       @Valid @RequestBody UserClustersRequest request) {
        return userClusterService.replaceMyClusters(userId, request.clusterIds());
    }
}
