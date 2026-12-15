package com.trendizm.backend.rating.application.port.out;

import com.trendizm.backend.rating.application.port.out.external.ReviewContentId;
import com.trendizm.backend.rating.application.port.out.external.ReviewCount;
import com.trendizm.backend.rating.application.port.out.external.SentimentCount;
import com.trendizm.backend.rating.domain.entity.Rating;
import com.trendizm.backend.rating.domain.enums.RatingStatus;
import com.trendizm.backend.rating.domain.enums.Sentiment;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * 후기(ratings) 저장소. 구현체는 adapter/out/persistence/JpaRatingRepository (Spring Data가 자동 구현).
 * 메서드 이름을 Spring Data 규칙(findByXxx 등)대로 추가하면 쿼리를 따로 쓰지 않아도 된다.
 */
public interface RatingRepository {

    Rating save(Rating rating);

    Optional<Rating> findById(Long id);

    /** 관리자 신고 목록에 붙일 후기 */
    List<Rating> findByIdIn(Collection<Long> ids);

    Optional<Rating> findByContentIdAndUserId(Long contentId, Long userId);

    /** 바뀐 내용을 DB에 바로 반영한다. updated_at(@LastModifiedDate)은 이때 채워진다 (JpaRepository가 구현) */
    void flush();

    /**
     * 후기를 추가한다. (content_id, user_id)가 이미 있으면 아무것도 하지 않는다(동시에 처음 작성해도 한 줄만 생긴다).
     * 값 검사는 하지 않으므로 Rating.create로 먼저 검사한 값을 넘긴다.
     * @return 추가한 행 수 (0 또는 1)
     */
    int insertIfAbsent(Long contentId, Long userId, String sentiment, int score, String title, String body,
                       Integer progress, String warning);

    /**
     * 노출 상태만 바꾼다. updated_at은 작성자가 수정한 시각이라 건드리지 않는다.
     * 이미 그 상태인 후기는 바꾸지 않는다. 확인과 변경이 쿼리 하나라 관리자 숨김이 겹쳐도 한 번만 1이 된다
     * @return 바꾼 행 수. 없는 후기이거나 이미 그 상태면 0
     */
    int updateStatus(Long id, RatingStatus status);

    Page<Rating> findByContentIdAndStatus(Long contentId, RatingStatus status, Pageable pageable);

    Page<Rating> findByContentIdAndStatusAndSentiment(Long contentId, RatingStatus status, Sentiment sentiment,
                                                      Pageable pageable);

    // 아래 조회와 집계는 공개 후기(PUBLIC)만 본다

    /** 공감 많은 순 (같으면 최신순). pageable의 정렬은 쓰지 않는다 */
    Page<Rating> findByContentIdOrderByLikes(Long contentId, Pageable pageable);

    /** 호/불호로 거른 공감 많은 순 (같으면 최신순). pageable의 정렬은 쓰지 않는다 */
    Page<Rating> findByContentIdAndSentimentOrderByLikes(Long contentId, Sentiment sentiment, Pageable pageable);

    /** 콘텐츠·호불호별 후기 수와 평균 별점. 후기가 없는 조합은 결과에 없다 */
    List<SentimentCount> countGroupByContentIdAndSentiment(Collection<Long> contentIds);

    /** 목록 미리보기용. 콘텐츠·호불호마다 공감 많은 후기를 limit개씩 (같으면 최신 후기). 순서는 보장하지 않는다 */
    List<Rating> findTopLikedByContentIds(Collection<Long> contentIds, int limit);

    /** 콘텐츠에 고른 호/불호로 공개 후기를 남긴 회원 id (관리자 특성 집계). 순서는 보장하지 않는다 */
    List<Long> findPublicUserIdsByContentIdAndSentiment(Long contentId, Sentiment sentiment);

    /** reviewIds 중 contentIds에 속한 후기의 콘텐츠 id. 숨긴 후기도 준다. 두 칼럼만 읽는다 */
    List<ReviewContentId> findReviewContentIds(Collection<Long> reviewIds, Collection<Long> contentIds);

    /** 작성자 id별 후기 수(숨긴 후기 포함). 하나도 없는 회원은 결과에 없다 */
    List<ReviewCount> countGroupByUserId(Collection<Long> userIds);

    /** 회원이 쓴 후기(숨긴 후기 포함). 정렬은 pageable로 준다. 개수는 countGroupByUserId와 같은 조건이다 */
    Page<Rating> findByUserId(Long userId, Pageable pageable);
}
