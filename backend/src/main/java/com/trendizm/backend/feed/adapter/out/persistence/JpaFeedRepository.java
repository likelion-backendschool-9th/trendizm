package com.trendizm.backend.feed.adapter.out.persistence;

import com.trendizm.backend.feed.application.port.out.FeedRepository;
import com.trendizm.backend.feed.application.port.out.external.FeedScore;
import com.trendizm.backend.feed.application.port.out.external.FeedStatusCount;
import com.trendizm.backend.feed.domain.entity.Feed;
import com.trendizm.backend.feed.domain.enums.FeedFormat;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import com.trendizm.backend.feed.domain.enums.FeedStatus;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * FeedRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 FeedRepository만 알고 이 인터페이스는 모른다.
 * 쿼리는 out 포트에 JPA를 노출하지 않으려고 여기에 둔다.
 * 게시일 정렬과 커서 비교는 게시일을 모르면 1970-01-01로 보는 값(SORT_PUBLISHED_AT)으로 한다(Feed 주석).
 * 공개 클러스터는 id를 미리 읽어 넘기지 않고 쿼리 안에서 clusters와 이어 거른다(OPEN).
 */
public interface JpaFeedRepository extends JpaRepository<Feed, Long>, FeedRepository {

    /** 개인화 점수. 피드 ↔ feed_clusters ↔ user_clusters를 잇고 피드마다 더한다 */
    String SCORE = "sum(uc.relevance * fc.relevance)";

    /** 정렬용 게시일. 게시일을 모르면 Feed.UNKNOWN_PUBLISHED_AT(1970-01-01)으로 보아 맨 뒤에 둔다(Feed.getSortPublishedAt과 같다) */
    String SORT_PUBLISHED_AT = "coalesce(f.publishedAt, {ts '1970-01-01 00:00:00'})";

    /** 열린 클러스터: 공개 클러스터이거나 회원 취향과 이름이 같은 클러스터 */
    String OPEN = "(c.isPublic = true or c.id in :preferenceClusterIds)";

    /**
     * 관리자 목록의 거르는 조건. 목록 쿼리(수집순·게시순)와 개수 쿼리가 모두 이 하나를 쓴다.
     * 필터를 추가할 때 한 곳만 고치면 되고, 정렬에 따라 결과가 달라지거나 목록과 전체 개수가 어긋나지 않는다.
     * locate는 like와 달리 %·_를 글자 그대로 찾고, 빈 keyword는 모든 피드를 준다. 게시자 이름이 없으면 제목만 본다. lower는 영문 대소문자를 무시한다
     */
    String ADMIN_FILTER = " where f.status in :statuses and f.format in :formats and f.platform in :platforms"
            + " and (:keyword = ''"
            + "      or locate(lower(:keyword), lower(f.title)) > 0"
            + "      or (f.profileName is not null and locate(lower(:keyword), lower(f.profileName)) > 0))";

    @Override
    @Query("select new com.trendizm.backend.feed.application.port.out.external.FeedScore(f.id, " + SCORE
            + ", " + SORT_PUBLISHED_AT + ")"
            + " from Feed f"
            + " join FeedCluster fc on fc.feedId = f.id"
            + " join UserCluster uc on uc.clusterId = fc.clusterId"
            + " join Cluster c on c.id = fc.clusterId"
            + " where uc.userId = :userId and f.status = :status and f.format in :formats and " + OPEN
            + " group by f.id, f.publishedAt"
            + " having " + SCORE + " < :afterScore"
            + "   or (" + SCORE + " = :afterScore and (" + SORT_PUBLISHED_AT + " < :afterPublishedAt"
            + "       or (" + SORT_PUBLISHED_AT + " = :afterPublishedAt and f.id < :afterId)))"
            + " order by " + SCORE + " desc, " + SORT_PUBLISHED_AT + " desc, f.id desc")
    List<FeedScore> findPersonalFeedScores(@Param("userId") Long userId,
                                           @Param("preferenceClusterIds") Collection<Long> preferenceClusterIds,
                                           @Param("status") FeedStatus status,
                                           @Param("formats") Collection<FeedFormat> formats,
                                           @Param("afterScore") long afterScore,
                                           @Param("afterPublishedAt") LocalDateTime afterPublishedAt,
                                           @Param("afterId") Long afterId, Pageable pageable);

    @Override
    @Query("select f from Feed f"
            + " where f.status = :status and f.format in :formats"
            + " and exists (select 1 from FeedCluster fc join Cluster c on c.id = fc.clusterId"
            + "             where fc.feedId = f.id and " + OPEN + ")"
            + " and not exists (select 1 from FeedCluster fc join Cluster c on c.id = fc.clusterId"
            + "                 join UserCluster uc on uc.clusterId = fc.clusterId"
            + "                 where fc.feedId = f.id and uc.userId = :excludeUserId and " + OPEN + ")"
            + " and (" + SORT_PUBLISHED_AT + " < :afterPublishedAt"
            + "      or (" + SORT_PUBLISHED_AT + " = :afterPublishedAt and f.id < :afterId))"
            + " order by " + SORT_PUBLISHED_AT + " desc, f.id desc")
    List<Feed> findOpenFeeds(@Param("preferenceClusterIds") Collection<Long> preferenceClusterIds,
                             @Param("excludeUserId") Long excludeUserId, @Param("status") FeedStatus status,
                             @Param("formats") Collection<FeedFormat> formats,
                             @Param("afterPublishedAt") LocalDateTime afterPublishedAt, @Param("afterId") Long afterId,
                             Pageable pageable);

    @Override
    @Query("select f from Feed f"
            + " where f.status = :status and f.format in :formats"
            + " and exists (select 1 from FeedCluster fc join Cluster c on c.id = fc.clusterId"
            + "             where fc.feedId = f.id and fc.clusterId in :clusterIds and " + OPEN + ")"
            + " and (" + SORT_PUBLISHED_AT + " < :afterPublishedAt"
            + "      or (" + SORT_PUBLISHED_AT + " = :afterPublishedAt and f.id < :afterId))"
            + " order by " + SORT_PUBLISHED_AT + " desc, f.id desc")
    List<Feed> findClusterFeeds(@Param("clusterIds") Collection<Long> clusterIds,
                                @Param("preferenceClusterIds") Collection<Long> preferenceClusterIds,
                                @Param("status") FeedStatus status, @Param("formats") Collection<FeedFormat> formats,
                                @Param("afterPublishedAt") LocalDateTime afterPublishedAt,
                                @Param("afterId") Long afterId, Pageable pageable);

    @Override
    @Query("select f.thumbnail from Feed f where f.thumbnail is not null")
    List<String> findAllThumbnails();

    @Override
    @Query("select new com.trendizm.backend.feed.application.port.out.external.FeedStatusCount(f.status, count(f))"
            + " from Feed f group by f.status")
    List<FeedStatusCount> countGroupByStatus();

    /** 관리자 목록. 정렬은 pageable로 준다(최근 저장순). 거르는 조건은 ADMIN_FILTER */
    @Override
    @Query(value = "select f from Feed f" + ADMIN_FILTER,
            countQuery = "select count(f) from Feed f" + ADMIN_FILTER)
    Page<Feed> findForAdmin(@Param("statuses") Collection<FeedStatus> statuses,
                            @Param("formats") Collection<FeedFormat> formats,
                            @Param("platforms") Collection<FeedPlatform> platforms,
                            @Param("keyword") String keyword, Pageable pageable);

    /**
     * 관리자 목록을 게시일 최신순으로 준다. 조건은 findForAdmin과 같은 ADMIN_FILTER이고, 정렬만 SORT_PUBLISHED_AT 내림차순 다음 id 내림차순이다.
     * pageable의 정렬은 쓰지 않는다. 이름의 OrderBy는 정렬을 뜻한다(Spring Data 이름 규칙에서 By는 거르는 조건)
     */
    @Override
    @Query(value = "select f from Feed f" + ADMIN_FILTER + " order by " + SORT_PUBLISHED_AT + " desc, f.id desc",
            countQuery = "select count(f) from Feed f" + ADMIN_FILTER)
    Page<Feed> findForAdminOrderByPublishedAt(@Param("statuses") Collection<FeedStatus> statuses,
                                              @Param("formats") Collection<FeedFormat> formats,
                                              @Param("platforms") Collection<FeedPlatform> platforms,
                                              @Param("keyword") String keyword, Pageable pageable);
}
