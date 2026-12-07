package com.trendizm.backend.feed.adapter.out.persistence;

import com.trendizm.backend.feed.application.port.out.FeedRepository;
import com.trendizm.backend.feed.application.port.out.FeedScore;
import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.enums.FeedFormat;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * FeedRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 FeedRepository만 알고 이 인터페이스는 모른다.
 * 쿼리는 out 포트에 JPA를 노출하지 않으려고 여기에 둔다.
 * 게시일 정렬은 coalesce(게시일, :oldest)로 한다. nulls last는 쓰지 않는다. Hibernate가 DB 기본 null 정렬과 같다고 보면 SQL에서 빼는데,
 * 그 판단이 테스트 H2 설정(DEFAULT_NULL_ORDERING=HIGH, PostgreSQL과 같음)과 달라 게시일 없는 피드가 앞에 나왔다.
 * coalesce는 커서 비교(keyset)에도 그대로 쓸 수 있다.
 */
public interface JpaFeedRepository extends JpaRepository<Feed, Long>, FeedRepository {

    /** 개인화 점수. 피드 ↔ feed_clusters ↔ user_clusters를 잇고 피드마다 더한다 */
    String SCORE = "sum(uc.relevance * fc.relevance)";

    String PUBLISHED = "coalesce(f.publishedAt, :oldest)";

    @Override
    @Query("select new com.trendizm.backend.feed.application.port.out.FeedScore(f.id, " + SCORE + ", " + PUBLISHED + ")"
            + " from Feed f"
            + " join FeedCluster fc on fc.feedId = f.id"
            + " join UserCluster uc on uc.clusterId = fc.clusterId"
            + " where uc.userId = :userId and f.status = :status and f.format in :formats"
            + " group by f.id, f.publishedAt"
            + " having " + SCORE + " < :afterScore"
            + "   or (" + SCORE + " = :afterScore and (" + PUBLISHED + " < :afterPublishedAt"
            + "       or (" + PUBLISHED + " = :afterPublishedAt and f.id < :afterId)))"
            + " order by " + SCORE + " desc, " + PUBLISHED + " desc, f.id desc")
    List<FeedScore> findPersonalFeedScores(@Param("userId") Long userId, @Param("status") FeedStatus status,
                                           @Param("formats") Collection<FeedFormat> formats,
                                           @Param("afterScore") long afterScore,
                                           @Param("afterPublishedAt") LocalDateTime afterPublishedAt,
                                           @Param("afterId") Long afterId, @Param("oldest") LocalDateTime oldest,
                                           Pageable pageable);

    @Override
    @Query("select f from Feed f"
            + " where f.status = :status and f.format in :formats"
            + " and exists (select 1 from FeedCluster fc where fc.feedId = f.id and fc.clusterId in :clusterIds)"
            + " and not exists (select 1 from FeedCluster pfc, UserCluster uc"
            + "                 where pfc.feedId = f.id and uc.clusterId = pfc.clusterId and uc.userId = :excludeUserId)"
            + " and (" + PUBLISHED + " < :afterPublishedAt"
            + "      or (" + PUBLISHED + " = :afterPublishedAt and f.id < :afterId))"
            + " order by " + PUBLISHED + " desc, f.id desc")
    List<Feed> findOpenFeeds(@Param("clusterIds") Collection<Long> clusterIds,
                             @Param("excludeUserId") Long excludeUserId, @Param("status") FeedStatus status,
                             @Param("formats") Collection<FeedFormat> formats,
                             @Param("afterPublishedAt") LocalDateTime afterPublishedAt, @Param("afterId") Long afterId,
                             @Param("oldest") LocalDateTime oldest, Pageable pageable);

    @Override
    @Query("select f.thumbnail from Feed f where f.thumbnail is not null")
    List<String> findAllThumbnails();
}
