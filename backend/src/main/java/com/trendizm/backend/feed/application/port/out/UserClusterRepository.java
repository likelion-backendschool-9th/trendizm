package com.trendizm.backend.feed.application.port.out;

import com.trendizm.backend.feed.domain.entity.UserCluster;
import java.util.Collection;
import java.util.List;

/**
 * 구현체는 adapter/out/persistence/JpaUserClusterRepository (Spring Data가 자동 구현).
 * 다시 계산할 때(FeedClickServiceImpl)와 회원이 직접 바꿀 때(UserClusterServiceImpl)가 동시에 돌 수 있어서,
 * 새 줄은 save 대신 insertIfAbsent로 넣는다.
 */
public interface UserClusterRepository {

    UserCluster save(UserCluster userCluster);

    /** 그 회원의 클러스터 전부. 순서는 정하지 않는다 */
    List<UserCluster> findByUserId(Long userId);

    /** 그 회원의 클러스터 전부. 연관도 높은 순, 같으면 클러스터 id 순 */
    List<UserCluster> findByUserIdOrderByRelevanceDescClusterIdAsc(Long userId);

    /** 그 회원의 클러스터 수 */
    long countByUserId(Long userId);

    /**
     * 그 회원의 클러스터 중 열린 클러스터(공개이거나 preferenceClusterIds 중 하나)의 수. 개인화 목록에 쓰이는 회원 클러스터 수다.
     * preferenceClusterIds는 비어 있으면 안 된다(FeedRepository.NO_CLUSTERS). 구현은 JpaUserClusterRepository의 @Query
     */
    long countOpenByUserId(Long userId, Collection<Long> preferenceClusterIds);

    /**
     * 회원과 클러스터를 잇는다. 이미 있으면 아무것도 하지 않는다(동시에 불러도 한 줄만 생긴다).
     * @return 추가한 행 수 (0 또는 1)
     */
    int insertIfAbsent(Long userId, Long clusterId, int relevance);

    /** 그 회원의 클러스터 중 clusterIds(비어 있으면 안 된다)를 지운다. 구현은 JpaUserClusterRepository의 @Query */
    int deleteByUserIdAndClusterIdIn(Long userId, Collection<Long> clusterIds);

    /** 그 회원의 클러스터를 모두 지우고 지운 수를 준다(탈퇴 회원 익명화). 구현은 JpaUserClusterRepository의 @Query */
    int deleteAllOfUser(Long userId);
}
