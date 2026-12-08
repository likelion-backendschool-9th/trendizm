package com.trendizm.backend.feed.application.port.in;

import com.trendizm.backend.feed.application.dto.FeedAdminCluster;
import com.trendizm.backend.feed.application.dto.FeedAdminStats;
import com.trendizm.backend.feed.application.dto.FeedAdminSummary;
import com.trendizm.backend.feed.application.exception.FeedErrorCode;
import com.trendizm.backend.feed.application.port.FeedAdminService;
import com.trendizm.backend.feed.application.port.out.ClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedRepository;
import com.trendizm.backend.feed.application.port.out.FeedStatusCount;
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

    private static final List<FeedStatus> ALL_STATUSES = List.of(FeedStatus.values());
    private static final List<FeedFormat> ALL_FORMATS = List.of(FeedFormat.values());
    private static final List<FeedPlatform> ALL_PLATFORMS = List.of(FeedPlatform.values());

    private static final Comparator<FeedCluster> BY_RELEVANCE = Comparator.comparingInt(FeedCluster::getRelevance)
            .reversed()
            .thenComparingLong(FeedCluster::getId);

    private final FeedRepository feedRepository;
    private final FeedClusterRepository feedClusterRepository;
    private final ClusterRepository clusterRepository;

    @Override
    public PageResponse<FeedAdminSummary> getFeeds(String status, String format, String platform, String query,
                                                   String sort, int page, int size) {
        List<FeedStatus> statuses = statuses(status);
        List<FeedFormat> formats = formats(format);
        List<FeedPlatform> platforms = platforms(platform);
        String keyword = keyword(query);
        Page<Feed> feeds = switch (sortOf(sort)) {
            case "collected" -> feedRepository.findForAdmin(statuses, formats, platforms, keyword,
                    PageRequest.of(page, size, LATEST_FIRST));
            case "published" -> feedRepository.findForAdminByPublishedAt(statuses, formats, platforms, keyword,
                    PageRequest.of(page, size));
            default -> throw new BusinessException(FeedErrorCode.FEED_INVALID_SORT);
        };
        return toResponse(feeds);
    }

    @Override
    public FeedAdminStats getStats() {
        Map<FeedStatus, Long> counts = feedRepository.countGroupByStatus().stream()
                .collect(Collectors.toMap(FeedStatusCount::status, FeedStatusCount::count));
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        return new FeedAdminStats(total, counts.getOrDefault(FeedStatus.PUBLIC, 0L),
                counts.getOrDefault(FeedStatus.HIDDEN, 0L));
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
        return PageResponse.from(feeds,
                feed -> FeedAdminSummary.from(feed).withClusters(clusters.getOrDefault(feed.getId(), List.of())));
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
                        // 클러스터 행이 없는 연결(DB에서 직접 지운 경우)은 빼고 남은 것 중 상위 5개
                        .map(link -> toCluster(clusters.get(link.getClusterId()), link.getRelevance()))
                        .filter(Objects::nonNull)
                        .limit(CLUSTERS_PER_FEED)
                        .toList()));
    }

    private static FeedAdminCluster toCluster(Cluster cluster, int relevance) {
        return cluster == null ? null : new FeedAdminCluster(cluster.getName(), relevance, cluster.isPublic());
    }

    /** collected(기본, 최근 저장순) 또는 published(게시일 최신순). 비우면 collected */
    private static String sortOf(String sort) {
        String value = blankToNull(sort);
        if (value == null || value.equals("collected") || value.equals("published")) {
            return value == null ? "collected" : value;
        }
        throw new BusinessException(FeedErrorCode.FEED_INVALID_SORT);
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

    /** 검색어. 없으면 빈 문자열(전체). 앞뒤 공백은 admin이 지워서 넘긴다(AdminSearchKeyword) */
    private static String keyword(String query) {
        return query == null ? "" : query;
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String stripped = value.strip();
        return stripped.isEmpty() ? null : stripped;
    }
}
