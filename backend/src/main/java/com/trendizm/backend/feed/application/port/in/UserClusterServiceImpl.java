package com.trendizm.backend.feed.application.port.in;

import com.trendizm.backend.feed.application.dto.FeedsClustersMeResponse;
import com.trendizm.backend.feed.application.dto.FeedsClustersPreviewResponse;
import com.trendizm.backend.feed.application.dto.FeedsClustersResponse;
import com.trendizm.backend.feed.application.exception.FeedErrorCode;
import com.trendizm.backend.feed.application.port.UserClusterService;
import com.trendizm.backend.feed.application.port.in.lib.PreferenceQuestions;
import com.trendizm.backend.feed.application.port.out.ClusterRepository;
import com.trendizm.backend.feed.application.port.out.FeedClusterRepository;
import com.trendizm.backend.feed.application.port.out.UserClusterRepository;
import com.trendizm.backend.feed.application.port.out.external.ClusterFeedCount;
import com.trendizm.backend.feed.domain.entity.Cluster;
import com.trendizm.backend.feed.domain.entity.FeedCluster;
import com.trendizm.backend.feed.domain.entity.UserCluster;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.member.application.port.MemberService;
import java.util.ArrayList;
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
    private final FeedClusterRepository feedClusterRepository;
    /** 다른 도메인(member)은 in 포트로만 부른다 */
    private final MemberService memberService;

    @Override
    public PageResponse<FeedsClustersResponse> searchClusters(String query, int page) {
        String name = query == null ? "" : query.strip();
        return PageResponse.from(clusterRepository.findByIsPublicAndNameContainingIgnoreCaseOrderByIdDesc(true, name,
                PageRequest.of(page, PAGE_SIZE)), FeedsClustersResponse::from);
    }

    @Override
    public List<FeedsClustersPreviewResponse> getPreviewClusters(Long viewerId) {
        List<Cluster> mine = viewerId == null ? List.of() : myPreviewClusters(viewerId);
        List<FeedsClustersPreviewResponse> result = new ArrayList<>(PREVIEW_SIZE);
        mine.forEach(cluster -> result.add(toPreview(cluster, true)));
        if (result.size() == PREVIEW_SIZE) {
            return result;
        }
        // 인기 PREVIEW_SIZE개 중 내 클러스터와 겹치는 것은 내 클러스터 수 이하라서, 빼고도 남는 자리를 채울 만큼 남는다
        Set<Long> mineIds = mine.stream().map(Cluster::getId).collect(Collectors.toSet());
        Boolean popularMine = viewerId == null ? null : false;
        clusterRepository.findPublicOrderByFeedCount(FeedStatus.PUBLIC, PageRequest.of(0, PREVIEW_SIZE)).stream()
                .filter(cluster -> !mineIds.contains(cluster.getId()))
                .limit(PREVIEW_SIZE - result.size())
                .forEach(cluster -> result.add(toPreview(cluster, popularMine)));
        return result;
    }

    private static FeedsClustersPreviewResponse toPreview(Cluster cluster, Boolean mine) {
        return new FeedsClustersPreviewResponse(cluster.getId(), cluster.getName(), cluster.isPublic(), mine);
    }

    /**
     * 그 회원의 클러스터를 getMyClusters와 같은 순서로 PREVIEW_SIZE개. 없는 클러스터를 가리키는 줄은 뺀다.
     * 칩을 누르면 그 클러스터로 피드를 거르므로(FeedService.getClusterFeeds), 눌렀을 때 영상이 나오는 클러스터만 남긴다:
     * - 피드 목록과 같은 열린 클러스터: 공개 클러스터이거나 회원 취향(PreferenceQuestions)에서 고른 값과 이름이 같은 클러스터.
     *   클릭으로 들어온 비공개 클러스터(수집 때 새로 생겼거나 관리자가 닫은 것)는 뺀다
     * - 이은 공개 피드가 있는 클러스터. 피드가 없거나 숨긴 피드만 있는 클러스터는 뺀다
     */
    private List<Cluster> myPreviewClusters(Long userId) {
        List<UserCluster> rows = userClusterRepository.findByUserIdOrderByRelevanceDescClusterIdAsc(userId);
        if (rows.isEmpty()) {
            return List.of();
        }
        Set<String> preferences = Set.copyOf(memberService.findProfileValues(userId, PreferenceQuestions.CODES));
        Map<Long, Cluster> clusters = clusterRepository.findByIdIn(rows.stream().map(UserCluster::getClusterId).toList())
                .stream()
                .collect(Collectors.toMap(Cluster::getId, Function.identity()));
        List<Cluster> open = rows.stream()
                .map(row -> clusters.get(row.getClusterId()))
                .filter(Objects::nonNull)
                .filter(cluster -> cluster.isPublic() || preferences.contains(cluster.getName()))
                .toList();
        if (open.isEmpty()) {
            return List.of();
        }
        Set<Long> withFeeds = feedClusterRepository.countFeedsByClusterIdIn(
                        open.stream().map(Cluster::getId).toList(), FeedStatus.PUBLIC).stream()
                .map(ClusterFeedCount::clusterId)
                .collect(Collectors.toSet());
        return open.stream()
                .filter(cluster -> withFeeds.contains(cluster.getId()))
                .limit(PREVIEW_SIZE)
                .toList();
    }

    @Override
    public List<FeedsClustersMeResponse> getMyClusters(Long userId) {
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
                .map(row -> new FeedsClustersMeResponse(row.getClusterId(), names.get(row.getClusterId()),
                        row.getRelevance()))
                .toList();
    }

    /** 바꿀 내용을 모두 확인한 뒤에 지우고 넣는다. 확인에 실패하면 아무것도 바꾸지 않는다 */
    @Override
    @Transactional
    public List<FeedsClustersMeResponse> replaceMyClusters(Long userId, Collection<Long> clusterIds) {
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
