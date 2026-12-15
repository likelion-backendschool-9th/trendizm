package com.trendizm.backend.rating.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.point.application.port.PointService;
import com.trendizm.backend.rating.application.dto.RatingReviewResponse;
import com.trendizm.backend.rating.application.dto.RatingReviewsResponse;
import com.trendizm.backend.rating.application.dto.RatingsResponse;
import com.trendizm.backend.rating.application.dto.command.CreateRatingAccuseCommand;
import com.trendizm.backend.rating.application.dto.command.RatingContentQuery;
import com.trendizm.backend.rating.application.dto.command.RatingReviewQuery;
import com.trendizm.backend.rating.application.dto.command.RegisterRatingContentCommand;
import com.trendizm.backend.rating.application.dto.command.SaveRatingReviewCommand;
import com.trendizm.backend.rating.application.exception.RatingErrorCode;
import com.trendizm.backend.rating.application.port.RatingAccuseService;
import com.trendizm.backend.rating.application.port.RatingContentSort;
import com.trendizm.backend.rating.application.port.RatingService;
import com.trendizm.backend.rating.application.port.ReviewSort;
import com.trendizm.backend.rating.application.port.out.RatingRepository;
import com.trendizm.backend.rating.domain.entity.Rating;
import com.trendizm.backend.rating.domain.enums.Sentiment;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 후기 관리자 숨김·숨김 해제 */
@SpringBootTest
@Transactional
class RatingReviewVisibilityServiceTest {

    @Autowired
    private RatingService ratingService;

    @Autowired
    private RatingAccuseService ratingAccuseService;

    @Autowired
    private AccuseService accuseService;

    @Autowired
    private MemberService memberService;

    @Autowired
    private PointService pointService;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    private Long contentId;
    private Long writer;
    private Long other;
    private Long hiddenId;
    private Long visibleId;

    /** 같은 콘텐츠에 좋아요 후기 둘: writer의 1점(숨길 후기)과 other의 5점 */
    @BeforeEach
    void setUp() {
        contentId = content("드라마");
        writer = memberService.register(new RegisterMemberCommand("writer@test.com", "encoded", "작성자", false));
        other = memberService.register(new RegisterMemberCommand("other@test.com", "encoded", "다른사람", false));
        hiddenId = review(contentId, writer, 1);
        visibleId = review(contentId, other, 5);
    }

    private Long content(String title) {
        return ratingService.registerContent(new RegisterRatingContentCommand("drama",
                "ongoing", title, null, null, null, null, null)).id();
    }

    private static SaveRatingReviewCommand command(Long contentId, Long userId, int score) {
        return new SaveRatingReviewCommand(contentId, userId, Sentiment.LIKE, score, "제목", "본문", null, null);
    }

    private Long review(Long contentId, Long userId, int score) {
        return ratingService.saveReview(command(contentId, userId, score)).review().id();
    }

    private List<RatingsResponse> contents(RatingContentSort sort) {
        return ratingService.getContents(new RatingContentQuery(null, null, null, sort, 0, 20)).content();
    }

    private String status(Long reviewId) {
        return jdbcTemplate.queryForObject("SELECT status FROM ratings WHERE id = ?", String.class, reviewId);
    }

    private static void assertError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(code);
    }

    @Test
    @DisplayName("숨긴 후기는 호/불호 필터와 정렬 4종 어디에서도 나오지 않고 전체 개수에서도 빠진다")
    void 후기_목록() {
        ratingService.changeReviewVisibility(hiddenId, false);

        for (Sentiment sentiment : new Sentiment[] {null, Sentiment.LIKE}) {
            for (ReviewSort sort : ReviewSort.values()) {
                var page = ratingService.getReviews(new RatingReviewQuery(contentId, sentiment, sort, writer, 0, 20));
                assertThat(page.content()).extracting(RatingReviewsResponse::id).containsExactly(visibleId);
                // 한 건씩 조회하면 개수 쿼리가 따로 나간다
                assertThat(ratingService.getReviews(new RatingReviewQuery(contentId, sentiment, sort, null, 0, 1))
                        .totalElements()).isEqualTo(1);
            }
        }
    }

    @Test
    @DisplayName("숨긴 후기는 좋아요 수·평균 별점과 목록 카드 미리보기에서 빠진다")
    void 집계() {
        ratingService.changeReviewVisibility(hiddenId, false);

        assertThat(ratingService.getContent(contentId).stats().likeCount()).isEqualTo(1);
        assertThat(ratingService.getContent(contentId).stats().likeAverageScore()).isEqualTo(5.0);
        assertThat(contents(RatingContentSort.LATEST)).singleElement().satisfies(content -> {
            assertThat(content.stats().likeCount()).isEqualTo(1);
            assertThat(content.likePreviews()).extracting(RatingReviewResponse::id).containsExactly(visibleId);
        });
    }

    @Test
    @DisplayName("콘텐츠 정렬(리뷰 많은 순, 좋아요 많은 순, 평점 높은 순)도 숨긴 후기를 세지 않는다")
    void 콘텐츠_정렬() {
        // 숨기기 전: 후기 둘(1점, 5점). 다른 콘텐츠는 후기 하나(4점)
        Long rival = content("경쟁작");
        review(rival, writer, 4);
        assertThat(contents(RatingContentSort.REVIEWS).getFirst().id()).isEqualTo(contentId);
        assertThat(contents(RatingContentSort.LIKES).getFirst().id()).isEqualTo(contentId);

        // 5점 후기를 숨기면 후기 수가 1:1이 되고(같으면 최신 콘텐츠 먼저) 평균은 1점 대 4점이 된다
        ratingService.changeReviewVisibility(visibleId, false);
        assertThat(contents(RatingContentSort.REVIEWS).getFirst().id()).isEqualTo(rival);
        assertThat(contents(RatingContentSort.LIKES).getFirst().id()).isEqualTo(rival);

        // 1점 후기를 숨기고 5점만 남기면 평균이 3점에서 5점으로 올라 4점보다 앞선다
        ratingService.changeReviewVisibility(visibleId, true);
        assertThat(contents(RatingContentSort.SCORE).getFirst().id()).isEqualTo(rival);
        ratingService.changeReviewVisibility(hiddenId, false);
        assertThat(contents(RatingContentSort.SCORE).getFirst().id()).isEqualTo(contentId);
    }

    @Test
    @DisplayName("숨긴 후기는 공감·신고할 수 없다 (RATING_REVIEW_NOT_FOUND)")
    void 숨긴_후기_동작() {
        ratingService.changeReviewVisibility(hiddenId, false);

        assertError(() -> ratingService.likeReview(hiddenId, other), RatingErrorCode.RATING_REVIEW_NOT_FOUND);
        assertError(() -> ratingAccuseService.accuseReview(new CreateRatingAccuseCommand(hiddenId, other, "ad", null)),
                RatingErrorCode.RATING_REVIEW_NOT_FOUND);
    }

    @Test
    @DisplayName("작성자는 숨겨진 자기 후기를 조회할 수 있지만(hiddenByAdmin) 수정은 RATING_REVIEW_HIDDEN이고, 보상을 다시 받지도 않는다")
    void 작성자() {
        ratingService.changeReviewVisibility(hiddenId, false);

        assertThat(ratingService.getMyReview(contentId, writer)).hasValueSatisfying(
                review -> {
                    assertThat(review.id()).isEqualTo(hiddenId);
                    assertThat(review.hiddenByAdmin()).isTrue();
                });
        assertError(() -> ratingService.saveReview(command(contentId, writer, 5)), RatingErrorCode.RATING_REVIEW_HIDDEN);
        assertThat(status(hiddenId)).isEqualTo("HIDDEN");
        assertThat(pointService.getBalance(writer).balance()).isEqualTo(10);

        ratingService.changeReviewVisibility(hiddenId, true);
        assertThat(ratingService.getMyReview(contentId, writer)).hasValueSatisfying(
                review -> assertThat(review.hiddenByAdmin()).isFalse());
        assertThat(ratingService.saveReview(command(contentId, writer, 5)).created()).isFalse();
    }

    @Test
    @DisplayName("숨기고 풀어도 후기 수정 시각은 그대로다 (작성자가 수정한 것처럼 보이지 않는다)")
    void 수정_시각() {
        LocalDateTime past = LocalDateTime.of(2026, 1, 1, 0, 0);
        jdbcTemplate.update("UPDATE ratings SET updated_at = ? WHERE id = ?", past, hiddenId);
        entityManager.clear();

        ratingService.changeReviewVisibility(hiddenId, false);
        ratingService.changeReviewVisibility(hiddenId, true);
        entityManager.flush();

        assertThat(jdbcTemplate.queryForObject("SELECT updated_at FROM ratings WHERE id = ?", LocalDateTime.class,
                hiddenId)).isEqualTo(past);
    }

    @Test
    @DisplayName("작성자가 후기를 읽어 고치는 사이 관리자가 숨겨도, 작성자의 저장이 숨김을 되돌리지 않는다")
    void 수정과_숨김이_겹침() {
        entityManager.clear();
        Rating loaded = ratingRepository.findById(hiddenId).orElseThrow();
        jdbcTemplate.update("UPDATE ratings SET status = 'HIDDEN' WHERE id = ?", hiddenId);

        loaded.update(Sentiment.LIKE, 4, "고친 제목", "고친 본문", null, null);
        entityManager.flush();

        assertThat(status(hiddenId)).isEqualTo("HIDDEN");
    }

    @Test
    @DisplayName("숨기면 그 후기의 처리 대기 신고를 닫고, 없는 후기면 RATING_REVIEW_NOT_FOUND")
    void 신고_닫기() {
        ratingAccuseService.accuseReview(new CreateRatingAccuseCommand(hiddenId, other, "ad", null));

        ratingService.changeReviewVisibility(hiddenId, true);
        assertThat(accuseService.getOpenAccuses(Rating.TABLE_NAME, hiddenId)).hasSize(1);
        ratingService.changeReviewVisibility(hiddenId, false);
        assertThat(accuseService.getOpenAccuses(Rating.TABLE_NAME, hiddenId)).isEmpty();

        assertError(() -> ratingService.changeReviewVisibility(-1L, false), RatingErrorCode.RATING_REVIEW_NOT_FOUND);
    }
}
