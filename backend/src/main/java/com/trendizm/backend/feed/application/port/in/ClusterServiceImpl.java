package com.trendizm.backend.feed.application.port.in;

import com.trendizm.backend.feed.application.dto.ClusterBulkChange;
import com.trendizm.backend.feed.application.dto.ClusterResponse;
import com.trendizm.backend.feed.application.dto.ClusterSummary;
import com.trendizm.backend.feed.application.exception.FeedErrorCode;
import com.trendizm.backend.feed.application.port.ClusterService;
import com.trendizm.backend.feed.application.port.FeedCollectService;
import com.trendizm.backend.feed.application.port.out.ClusterFeedCount;
import com.trendizm.backend.feed.application.port.out.ClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedClusterRepository;
import com.trendizm.backend.feed.domain.entity.Cluster;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ClusterServiceImpl implements ClusterService {

    private final ClusterRepository clusterRepository;
    private final FeedClusterRepository feedClusterRepository;
    private final FeedCollectService feedCollectService;

    @Override
    public PageResponse<ClusterSummary> getClusters(Boolean isPublic, String query, int page) {
        String name = query == null ? "" : query.strip();
        PageRequest pageable = PageRequest.of(page, PAGE_SIZE);
        Page<Cluster> clusters = isPublic == null
                ? clusterRepository.findByNameContainingIgnoreCaseOrderByIdDesc(name, pageable)
                : clusterRepository.findByIsPublicAndNameContainingIgnoreCaseOrderByIdDesc(isPublic, name, pageable);
        Map<Long, Long> feedCounts = clusters.isEmpty() ? Map.of()
                : feedClusterRepository.countFeedsByClusterIdIn(
                                clusters.map(Cluster::getId).getContent(), FeedStatus.PUBLIC).stream()
                        .collect(Collectors.toMap(ClusterFeedCount::clusterId, ClusterFeedCount::feedCount));
        return PageResponse.from(clusters, cluster -> new ClusterSummary(cluster.getId(), cluster.getName(),
                cluster.isPublic(), feedCounts.getOrDefault(cluster.getId(), 0L)));
    }

    @Override
    @Transactional
    public List<ClusterResponse> openClusters(Collection<Long> clusterIds) {
        return change(clusterIds, Cluster::open);
    }

    @Override
    @Transactional
    public List<ClusterResponse> closeClusters(Collection<Long> clusterIds) {
        return change(clusterIds, Cluster::close);
    }

    @Override
    @Transactional
    public ClusterBulkChange openAll(Boolean isPublic, String query) {
        requireNotCollecting();
        // 공개만 고른 목록에는 비공개가 없어서 바꿀 것이 없다
        if (Boolean.TRUE.equals(isPublic)) {
            return new ClusterBulkChange(0);
        }
        return new ClusterBulkChange(clusterRepository.updatePublicByNamePattern(true, false, namePattern(query)));
    }

    @Override
    @Transactional
    public ClusterBulkChange closeAll(Boolean isPublic, String query) {
        requireNotCollecting();
        // 비공개만 고른 목록에는 공개가 없어서 바꿀 것이 없다
        if (Boolean.FALSE.equals(isPublic)) {
            return new ClusterBulkChange(0);
        }
        return new ClusterBulkChange(clusterRepository.updatePublicByNamePattern(false, true, namePattern(query)));
    }

    /**
     * 수집 중이면 FEED_COLLECT_RUNNING(409). 수집은 클러스터를 비공개로 계속 만들어서, 그 사이 전체를 바꾸면
     * 관리자가 화면에서 본 수보다 많이, 아직 보지 않은 새 클러스터까지 바뀐다
     */
    private void requireNotCollecting() {
        if (feedCollectService.getCollectStatus().state().isActive()) {
            throw new BusinessException(FeedErrorCode.FEED_COLLECT_RUNNING);
        }
    }

    /**
     * 목록 조회(findByNameContainingIgnoreCase)와 같은 패턴.
     * Spring Data가 묶는 값처럼 %로 감싸고, \ · _ · %는 역슬래시로 이스케이프한다. 빈 검색은 전부다.
     */
    private static String namePattern(String query) {
        String name = query == null ? "" : query.strip();
        String escaped = name.replace("\\", "\\\\").replace("_", "\\_").replace("%", "\\%");
        return "%" + escaped + "%";
    }

    /** 모두 있는지 먼저 확인하고 바꾼다(변경 감지로 저장). 하나라도 없으면 아무것도 바꾸지 않는다 */
    private List<ClusterResponse> change(Collection<Long> clusterIds, Consumer<Cluster> action) {
        Set<Long> ids = Set.copyOf(clusterIds);
        List<Cluster> clusters = clusterRepository.findByIdIn(ids);
        if (clusters.size() != ids.size()) {
            throw new BusinessException(FeedErrorCode.FEED_CLUSTER_NOT_FOUND);
        }
        clusters.forEach(action);
        return clusters.stream()
                .sorted(Comparator.comparing(Cluster::getId))
                .map(ClusterResponse::from)
                .toList();
    }
}
