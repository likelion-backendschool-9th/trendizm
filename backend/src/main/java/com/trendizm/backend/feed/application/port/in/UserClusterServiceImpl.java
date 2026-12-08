package com.trendizm.backend.feed.application.port.in;

import com.trendizm.backend.feed.application.dto.ClusterResponse;
import com.trendizm.backend.feed.application.dto.UserClusterSummary;
import com.trendizm.backend.feed.application.exception.FeedErrorCode;
import com.trendizm.backend.feed.application.port.UserClusterService;
import com.trendizm.backend.feed.application.port.out.ClusterRepository;
import com.trendizm.backend.feed.application.port.out.UserClusterRepository;
import com.trendizm.backend.feed.domain.entity.Cluster;
import com.trendizm.backend.feed.domain.entity.FeedCluster;
import com.trendizm.backend.feed.domain.entity.UserCluster;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 회원 클러스터 검색·조회·설정(UserClusterService 주석) */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserClusterServiceImpl implements UserClusterService {

    /** 회원이 새로 넣은 클러스터의 연관도. 직접 고른 것이라 가장 높게 둔다 */
    static final int ADDED_RELEVANCE = FeedCluster.RELEVANCE_MAX;

    private final ClusterRepository clusterRepository;
    private final UserClusterRepository userClusterRepository;

    @Override
    public PageResponse<ClusterResponse> searchClusters(String query, int page) {
        String name = query == null ? "" : query.strip();
        return PageResponse.from(clusterRepository.findByIsPublicAndNameContainingIgnoreCaseOrderByIdDesc(true, name,
                PageRequest.of(page, PAGE_SIZE)), ClusterResponse::from);
    }

    @Override
    public List<ClusterResponse> getPreviewClusters(Long viewerId) {
        List<ClusterResponse> mine = viewerId == null ? List.of() : myPreviewClusters(viewerId);
        if (!mine.isEmpty()) {
            return mine;
        }
        return clusterRepository.findPublicOrderByFeedCount(FeedStatus.PUBLIC, PageRequest.of(0, PREVIEW_SIZE)).stream()
                .map(ClusterResponse::from)
                .toList();
    }

    /** 그 회원의 클러스터를 getMyClusters와 같은 순서로 PREVIEW_SIZE개. 없는 클러스터를 가리키는 줄은 뺀다 */
    private List<ClusterResponse> myPreviewClusters(Long userId) {
        List<UserCluster> rows = userClusterRepository.findByUserIdOrderByRelevanceDescClusterIdAsc(userId);
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, Cluster> clusters = clusterRepository.findByIdIn(rows.stream().map(UserCluster::getClusterId).toList())
                .stream()
                .collect(Collectors.toMap(Cluster::getId, Function.identity()));
        return rows.stream()
                .map(row -> clusters.get(row.getClusterId()))
                .filter(Objects::nonNull)
                .limit(PREVIEW_SIZE)
                .map(ClusterResponse::from)
                .toList();
    }

    @Override
    public List<UserClusterSummary> getMyClusters(Long userId) {
        List<UserCluster> rows = userClusterRepository.findByUserIdOrderByRelevanceDescClusterIdAsc(userId);
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, String> names = clusterRepository.findByIdIn(rows.stream().map(UserCluster::getClusterId).toList())
                .stream()
                .collect(Collectors.toMap(Cluster::getId, Cluster::getName));
        // 클러스터는 지우지 않지만, 없는 클러스터를 가리키는 줄이 있으면 뺀다
        return rows.stream()
                .filter(row -> names.containsKey(row.getClusterId()))
                .map(row -> new UserClusterSummary(row.getClusterId(), names.get(row.getClusterId()),
                        row.getRelevance()))
                .toList();
    }

    /** 바꿀 내용을 모두 확인한 뒤에 지우고 넣는다. 확인에 실패하면 아무것도 바꾸지 않는다 */
    @Override
    @Transactional
    public List<UserClusterSummary> replaceMyClusters(Long userId, Collection<Long> clusterIds) {
        Set<Long> wanted = new LinkedHashSet<>(clusterIds);
        if (wanted.size() > UserCluster.MAX_PER_USER) {
            throw new IllegalArgumentException("회원 클러스터는 " + UserCluster.MAX_PER_USER + "개까지입니다: " + wanted.size());
        }
        Set<Long> current = userClusterRepository.findByUserId(userId).stream()
                .map(UserCluster::getClusterId)
                .collect(Collectors.toSet());
        List<Long> added = wanted.stream().filter(id -> !current.contains(id)).toList();
        if (!added.isEmpty()) {
            long openCount = clusterRepository.findByIdIn(added).stream().filter(Cluster::isPublic).count();
            if (openCount != added.size()) {
                throw new BusinessException(FeedErrorCode.FEED_CLUSTER_NOT_FOUND);
            }
        }
        List<Long> removed = current.stream().filter(id -> !wanted.contains(id)).toList();
        if (!removed.isEmpty()) {
            userClusterRepository.deleteByUserIdAndClusterIdIn(userId, removed);
        }
        // 그사이 클릭 반영이 같은 클러스터를 넣었으면 그 줄을 그대로 둔다
        added.forEach(clusterId -> userClusterRepository.insertIfAbsent(userId, clusterId, ADDED_RELEVANCE));
        return getMyClusters(userId);
    }
}
