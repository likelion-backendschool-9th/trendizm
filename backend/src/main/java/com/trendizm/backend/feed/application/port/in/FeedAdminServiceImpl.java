package com.trendizm.backend.feed.application.port.in;

import com.trendizm.backend.feed.application.dto.FeedAdminCluster;
import com.trendizm.backend.feed.application.dto.FeedAdminStats;
import com.trendizm.backend.feed.application.dto.FeedAdminSummary;
import com.trendizm.backend.feed.application.exception.FeedErrorCode;
import com.trendizm.backend.feed.application.port.FeedAdminService;
import com.trendizm.backend.feed.application.port.out.ClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedRepository;
import com.trendizm.backend.feed.domain.entity.Cluster;
import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.entity.FeedCluster;
import com.trendizm.backend.feed.domain.enums.FeedFormat;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FeedAdminServiceImpl implements FeedAdminService {

    /** 피드 하나에 목록으로 주는 클러스터 수. 연관도가 높은 것부터 */
    private static final int CLUSTERS_PER_FEED = 5;

    private static final Sort LATEST_FIRST = Sort.by(Sort.Direction.DESC, "id");

    private static final List<FeedStatus> ALL_STATUSES = List.of(FeedStatus.PUBLIC, FeedStatus.HIDDEN);
    private static final List<FeedFormat> ALL_FORMATS = List.of(FeedFormat.values());
    private static final List<FeedPlatform> ALL_PLATFORMS = List.of(FeedPlatform.values());

    /**
     * 검색어 앞뒤에서 지우는 보이지 않는 글자. 관리자 목록 검색(AdminSearchKeyword)과 같다.
     * String.strip()은 NBSP·폭 없는 공백을 공백으로 보지 않는다
     */
    private static final Pattern EDGE_BLANKS = Pattern.compile(
            "^[\\s\\p{Z}\\p{Cc}\\p{Cf}\\u115F\\u1160\\u3164\\uFFA0\\u2800]+|[\\s\\p{Z}\\p{Cc}\\p{Cf}\\u115F\\u1160\\u3164\\uFFA0\\u2800]+$");

    private static final Comparator<FeedCluster> BY_RELEVANCE = Comparator.comparingInt(FeedCluster::getRelevance)
            .reversed()
            .thenComparingLong(FeedCluster::getId);

    private final FeedRepository feedRepository;
    private final FeedClusterRepository feedClusterRepository;
    private final ClusterRepository clusterRepository;

    @Override
    public PageResponse<FeedAdminSummary> getFeeds(Boolean hidden, int page, int size) {
        String status = hidden == null ? "all" : hidden ? "hidden" : "public";
        return getFeeds(status, null, null, null, page, size);
    }

    @Override
    public PageResponse<FeedAdminSummary> getFeeds(String status, String format, String platform, String query,
                                                   int page, int size) {
        Page<Feed> feeds = feedRepository.findForAdmin(statuses(status), formats(format), platforms(platform),
                keyword(query), PageRequest.of(page, size, LATEST_FIRST));
        return toResponse(feeds);
    }

    @Override
    public FeedAdminStats getStats() {
        return new FeedAdminStats(feedRepository.count(), feedRepository.countByStatus(FeedStatus.PUBLIC),
                feedRepository.countByStatus(FeedStatus.HIDDEN));
    }

    /** 변경 감지로 저장한다 */
    @Override
    @Transactional
    public FeedAdminSummary changeVisibility(Long feedId, boolean hidden) {
        Feed feed = feedRepository.findById(feedId)
                .orElseThrow(() -> new BusinessException(FeedErrorCode.FEED_NOT_FOUND));
        if (hidden) {
            feed.hide();
        } else {
            feed.show();
        }
        return FeedAdminSummary.from(feed).withClusters(clustersOf(List.of(feed)).getOrDefault(feed.getId(), List.of()));
    }

    private PageResponse<FeedAdminSummary> toResponse(Page<Feed> feeds) {
        Map<Long, List<FeedAdminCluster>> clusters = clustersOf(feeds.getContent());
        List<FeedAdminSummary> content = feeds.getContent().stream()
                .map(feed -> FeedAdminSummary.from(feed).withClusters(clusters.getOrDefault(feed.getId(), List.of())))
                .toList();
        return new PageResponse<>(content, feeds.getNumber(), feeds.getSize(), feeds.getTotalElements(),
                feeds.getTotalPages(), feeds.hasNext());
    }

    /** 이 페이지의 클러스터를 피드마다 따로 읽지 않고 한 번에 읽는다. 피드가 없으면 조회하지 않는다 */
    private Map<Long, List<FeedAdminCluster>> clustersOf(List<Feed> feeds) {
        if (feeds.isEmpty()) {
            return Map.of();
        }
        List<Long> feedIds = feeds.stream().map(Feed::getId).toList();
        List<FeedCluster> links = feedClusterRepository.findByFeedIdIn(feedIds);
        if (links.isEmpty()) {
            return Map.of();
        }
        Map<Long, Cluster> clusters = clusterRepository
                .findByIdIn(links.stream().map(FeedCluster::getClusterId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Cluster::getId, cluster -> cluster));
        return links.stream().collect(Collectors.groupingBy(FeedCluster::getFeedId)).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().stream()
                        .sorted(BY_RELEVANCE)
                        .limit(CLUSTERS_PER_FEED)
                        .map(link -> toCluster(clusters.get(link.getClusterId()), link.getRelevance()))
                        .filter(Objects::nonNull)
                        .toList()));
    }

    private static FeedAdminCluster toCluster(Cluster cluster, int relevance) {
        return cluster == null ? null : new FeedAdminCluster(cluster.getName(), relevance, cluster.isPublic());
    }

    private static List<FeedStatus> statuses(String status) {
        String value = blankToNull(status);
        if (value == null || value.equals("all")) {
            return ALL_STATUSES;
        }
        return switch (value) {
            case "public" -> List.of(FeedStatus.PUBLIC);
            case "hidden" -> List.of(FeedStatus.HIDDEN);
            default -> throw new BusinessException(FeedErrorCode.FEED_INVALID_STATUS);
        };
    }

    private static List<FeedFormat> formats(String format) {
        String value = blankToNull(format);
        if (value == null) {
            return ALL_FORMATS;
        }
        return switch (value) {
            case "long" -> List.of(FeedFormat.LONG);
            case "short" -> List.of(FeedFormat.SHORT);
            default -> throw new BusinessException(FeedErrorCode.FEED_INVALID_FORMAT);
        };
    }

    private static List<FeedPlatform> platforms(String platform) {
        String value = blankToNull(platform);
        if (value == null) {
            return ALL_PLATFORMS;
        }
        return FeedPlatform.fromSlug(value).map(List::of)
                .orElseThrow(() -> new BusinessException(FeedErrorCode.FEED_INVALID_PLATFORM));
    }

    /** 앞뒤의 보이지 않는 글자를 지운 검색어. 없으면 빈 문자열(전체) */
    private static String keyword(String query) {
        if (query == null) {
            return "";
        }
        return EDGE_BLANKS.matcher(query).replaceAll("");
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String stripped = value.strip();
        return stripped.isEmpty() ? null : stripped;
    }
}
