package com.trendizm.backend.rating.adapter.out.persistence;

import com.trendizm.backend.rating.application.port.out.RatingRepository;
import com.trendizm.backend.rating.application.port.out.external.ReviewContentId;
import com.trendizm.backend.rating.application.port.out.external.ReviewCount;
import com.trendizm.backend.rating.application.port.out.external.SentimentCount;
import com.trendizm.backend.rating.domain.entity.Rating;
import com.trendizm.backend.rating.domain.enums.RatingStatus;
import com.trendizm.backend.rating.domain.enums.Sentiment;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** RatingRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 RatingRepository만 알고 이 인터페이스는 모른다. */
public interface JpaRatingRepository extends JpaRepository<Rating, Long>, RatingRepository {

    /**
     * (content_id, user_id) 유니크 제약에 걸리면 넣지 않는다. 충돌 대상을 적지 않은 형태는 H2도 지원한다.
     * 네이티브 INSERT라 JPA Auditing이 동작하지 않아서 created_at·updated_at을 직접 채운다.
     */
    @Override
    @Modifying
    @Query(value = """
            INSERT INTO ratings (content_id, user_id, sentiment, score, title, body, progress, warning, status,
                                 created_at, updated_at)
            VALUES (:contentId, :userId, :sentiment, :score, :title, :body, :progress, :warning, 'PUBLIC',
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("contentId") Long contentId, @Param("userId") Long userId,
                       @Param("sentiment") String sentiment, @Param("score") int score, @Param("title") String title,
                       @Param("body") String body, @Param("progress") Integer progress,
                       @Param("warning") String warning);

    /** 이미 읽어 둔 엔티티가 예전 상태로 남지 않게 실행 전에 반영하고(flush) 실행 뒤에 비운다(clear) */
    @Override
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Rating r set r.status = :status where r.id = :id and r.status <> :status")
    int updateStatus(@Param("id") Long id, @Param("status") RatingStatus status);

    @Override
    @Query("""
            select new com.trendizm.backend.rating.application.port.out.external.SentimentCount(
                r.contentId, r.sentiment, count(r), avg(r.score))
            from Rating r
            where r.contentId in :contentIds
              and r.status = com.trendizm.backend.rating.domain.enums.RatingStatus.PUBLIC
            group by r.contentId, r.sentiment
            """)
    List<SentimentCount> countGroupByContentIdAndSentiment(@Param("contentIds") Collection<Long> contentIds);

    /** 콘텐츠·호불호별로 공감 수 순위를 매겨(row_number) 앞의 limit개만 가져온다. 콘텐츠마다 따로 조회하지 않으려고 한 번에 묶는다 */
    @Override
    @Query(value = """
            select ranked.* from (
                select r.*, row_number() over (
                    partition by r.content_id, r.sentiment
                    order by (select count(*) from rating_likes l where l.rating_id = r.id) desc, r.id desc) as rn
                from ratings r
                where r.content_id in (:contentIds) and r.status = 'PUBLIC'
            ) ranked
            where ranked.rn <= :limit
            """, nativeQuery = true)
    List<Rating> findTopLikedByContentIds(@Param("contentIds") Collection<Long> contentIds, @Param("limit") int limit);

    @Override
    @Query(value = """
            select r from Rating r
            where r.contentId = :contentId
              and r.status = com.trendizm.backend.rating.domain.enums.RatingStatus.PUBLIC
            order by (select count(l) from RatingLike l where l.ratingId = r.id) desc, r.id desc
            """,
            countQuery = """
            select count(r) from Rating r
            where r.contentId = :contentId
              and r.status = com.trendizm.backend.rating.domain.enums.RatingStatus.PUBLIC
            """)
    Page<Rating> findByContentIdOrderByLikes(@Param("contentId") Long contentId, Pageable pageable);

    @Override
    @Query(value = """
            select r from Rating r
            where r.contentId = :contentId and r.sentiment = :sentiment
              and r.status = com.trendizm.backend.rating.domain.enums.RatingStatus.PUBLIC
            order by (select count(l) from RatingLike l where l.ratingId = r.id) desc, r.id desc
            """,
            countQuery = """
            select count(r) from Rating r
            where r.contentId = :contentId and r.sentiment = :sentiment
              and r.status = com.trendizm.backend.rating.domain.enums.RatingStatus.PUBLIC
            """)
    Page<Rating> findByContentIdAndSentimentOrderByLikes(@Param("contentId") Long contentId,
                                                         @Param("sentiment") Sentiment sentiment, Pageable pageable);

    @Override
    @Query("""
            select new com.trendizm.backend.rating.application.port.out.external.ReviewCount(r.userId, count(r))
            from Rating r
            where r.userId in :userIds
            group by r.userId
            """)
    List<ReviewCount> countGroupByUserId(@Param("userIds") Collection<Long> userIds);

    /** INDEX(content_id, status, sentiment, score)로 후기를 찾는다 */
    @Override
    @Query("""
            select r.userId from Rating r
            where r.contentId = :contentId and r.sentiment = :sentiment
              and r.status = com.trendizm.backend.rating.domain.enums.RatingStatus.PUBLIC
            """)
    List<Long> findPublicUserIdsByContentIdAndSentiment(@Param("contentId") Long contentId,
                                                        @Param("sentiment") Sentiment sentiment);

    @Override
    @Query("""
            select new com.trendizm.backend.rating.application.port.out.external.ReviewContentId(r.id, r.contentId)
            from Rating r
            where r.id in :reviewIds and r.contentId in :contentIds
            """)
    List<ReviewContentId> findReviewContentIds(@Param("reviewIds") Collection<Long> reviewIds,
                                               @Param("contentIds") Collection<Long> contentIds);
}
