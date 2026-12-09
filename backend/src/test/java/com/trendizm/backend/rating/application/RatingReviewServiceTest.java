package com.trendizm.backend.rating.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.member.application.dto.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.point.application.port.PointHistoryFilter;
import com.trendizm.backend.point.application.port.PointService;
import com.trendizm.backend.rating.application.dto.RatingReviewQuery;
import com.trendizm.backend.rating.application.dto.RatingReviewResponse;
import com.trendizm.backend.rating.application.dto.RatingReviewSaveResult;
import com.trendizm.backend.rating.application.dto.RegisterRatingContentCommand;
import com.trendizm.backend.rating.application.dto.SaveRatingReviewCommand;
import com.trendizm.backend.rating.application.exception.RatingErrorCode;
import com.trendizm.backend.rating.application.port.RatingService;
import com.trendizm.backend.rating.application.port.out.RatingRepository;
import com.trendizm.backend.rating.application.port.ReviewSort;
import com.trendizm.backend.rating.domain.enums.Sentiment;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class RatingReviewServiceTest {

    @Autowired
    private RatingService ratingService;

    @Autowired
    private MemberService memberService;

    @Autowired
    private PointService pointService;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private EntityManager entityManager;

    private Long contentId;
    private Long alice;
    private Long bob;
    private Long carol;

    @BeforeEach
    void setUp() {
        contentId = ratingService.registerContent(new RegisterRatingContentCommand("drama",
                "ongoing", "드라마", null, null, null, null, null)).id();
        alice = memberService.register(new RegisterMemberCommand("alice@test.com", "encoded", "앨리스", false));
        bob = memberService.register(new RegisterMemberCommand("bob@test.com", "encoded", "밥", false));
        carol = memberService.register(new RegisterMemberCommand("carol@test.com", "encoded", "캐롤", false));
    }

    private RatingReviewSaveResult save(Long userId, Sentiment sentiment, int score) {
        return ratingService.saveReview(new SaveRatingReviewCommand(contentId, userId, sentiment, score,
                "제목", "본문", null, null));
    }

    private List<Long> reviewIds(Sentiment sentiment, ReviewSort sort) {
        return ratingService.getReviews(new RatingReviewQuery(contentId, sentiment, sort, null, 0, 20))
                .content().stream().map(RatingReviewResponse::id).toList();
    }

    @Test
    @DisplayName("처음 후기를 쓰면 새로 만들고 10P를 적립한다")
    void 첫_후기() {
        RatingReviewSaveResult result = ratingService.saveReview(new SaveRatingReviewCommand(contentId, alice,
                Sentiment.LIKE, 5, "최고", "재밌어요", 8, null));

        assertThat(result.created()).isTrue();
        assertThat(result.rewardPoint()).isEqualTo(10);
        assertThat(result.review().sentiment().slug()).isEqualTo("like");
        assertThat(result.review().sentiment().label()).isEqualTo("좋아요");
        assertThat(result.review().progress()).isEqualTo(8);
        assertThat(result.review().authorNickname()).isEqualTo("앨리스");
        assertThat(result.review().mine()).isTrue();
        assertThat(result.review().createdAt()).isNotNull();
        assertThat(pointService.getBalance(alice).balance()).isEqualTo(10);
        assertThat(pointService.getHistories(alice, PointHistoryFilter.EARN, 0, 20).content())
                .singleElement().satisfies(history -> assertThat(history.type()).isEqualTo("REWARD"));
    }

    @Test
    @DisplayName("출시 예정 콘텐츠에는 후기를 쓸 수 없다(RATING_CONTENT_NOT_RELEASED). 저장도 보상도 없다")
    void 출시_예정_후기는_거절() {
        Long upcoming = ratingService.registerContent(new RegisterRatingContentCommand("drama",
                "upcoming", "방영 예정 드라마", null, null, null, null, null)).id();

        assertThatThrownBy(() -> ratingService.saveReview(new SaveRatingReviewCommand(upcoming, alice,
                Sentiment.LIKE, 5, "기대돼요", "예고편이 좋아요", null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode())
                .isEqualTo(RatingErrorCode.RATING_CONTENT_NOT_RELEASED);

        assertThat(ratingService.getMyReview(upcoming, alice)).isEmpty();
        assertThat(pointService.getBalance(alice).balance()).isZero();
        assertThat(pointService.getHistories(alice, PointHistoryFilter.EARN, 0, 20).content()).isEmpty();
    }

    @Test
    @DisplayName("이미 후기가 있으면 수정하고, 보상은 다시 주지 않는다")
    void 후기_수정() {
        Long reviewId = save(alice, Sentiment.LIKE, 5).review().id();

        RatingReviewSaveResult updated = ratingService.saveReview(new SaveRatingReviewCommand(contentId, alice,
                Sentiment.DISLIKE, 2, "다시 보니 별로", "뒤로 갈수록 아쉬워요", null, null));

        assertThat(updated.created()).isFalse();
        assertThat(updated.rewardPoint()).isZero();
        assertThat(updated.review().id()).isEqualTo(reviewId);
        assertThat(updated.review().sentiment().slug()).isEqualTo("dislike");
        assertThat(updated.review().score()).isEqualTo(2);
        assertThat(updated.review().title()).isEqualTo("다시 보니 별로");
        assertThat(pointService.getBalance(alice).balance()).isEqualTo(10);
        assertThat(ratingService.getReviews(new RatingReviewQuery(contentId, null, null, null, 0, 20))
                .totalElements()).isEqualTo(1);
        assertThat(ratingService.getContent(contentId).stats().dislikeCount())
                .as("수정한 호/불호가 집계에 반영된다").isEqualTo(1);
    }

    @Test
    @DisplayName("내 후기는 호/불호·정렬·페이지와 상관없이 하나를 돌려주고, 쓰지 않았으면 비어 있다")
    void 내_후기() {
        save(bob, Sentiment.LIKE, 5);
        Long mine = ratingService.saveReview(new SaveRatingReviewCommand(contentId, alice,
                Sentiment.DISLIKE, 2, "별로", "아쉬워요", null, "결말 포함")).review().id();

        assertThat(ratingService.getMyReview(contentId, alice)).hasValueSatisfying(review -> {
            assertThat(review.id()).isEqualTo(mine);
            assertThat(review.sentiment().slug()).isEqualTo("dislike");
            assertThat(review.warning()).isEqualTo("결말 포함");
            assertThat(review.mine()).isTrue();
            assertThat(review.authorNickname()).isEqualTo("앨리스");
        });
        assertThat(ratingService.getMyReview(contentId, carol)).isEmpty();
    }

    @Test
    @DisplayName("숨긴 콘텐츠의 내 후기는 RATING_CONTENT_NOT_FOUND")
    void 숨긴_콘텐츠의_내_후기() {
        save(alice, Sentiment.LIKE, 5);
        ratingService.changeContentVisibility(contentId, false);

        assertThatThrownBy(() -> ratingService.getMyReview(contentId, alice))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(RatingErrorCode.RATING_CONTENT_NOT_FOUND);
    }

    @Test
    @DisplayName("경고문을 넣으면 가린 후기로 저장되고, 수정할 때 경고문을 빼면 가리기가 풀린다")
    void 후기_가리기() {
        RatingReviewSaveResult hidden = ratingService.saveReview(new SaveRatingReviewCommand(contentId, alice,
                Sentiment.LIKE, 5, "최고", "마지막에 주인공이...", null, "12화 결말 포함"));
        assertThat(hidden.created()).isTrue();
        assertThat(hidden.review().warning()).isEqualTo("12화 결말 포함");
        assertThat(ratingService.getReviews(new RatingReviewQuery(contentId, null, null, null, 0, 20))
                .content()).singleElement()
                .satisfies(review -> assertThat(review.warning()).isEqualTo("12화 결말 포함"));

        RatingReviewSaveResult opened = ratingService.saveReview(new SaveRatingReviewCommand(contentId, alice,
                Sentiment.LIKE, 5, "최고", "재밌어요", null, null));
        assertThat(opened.created()).isFalse();
        assertThat(opened.review().warning()).isNull();
    }

    @Test
    @DisplayName("후기 목록은 최신순이 기본이고, 호/불호로 거르고 별점순으로 정렬한다")
    void 후기_목록() {
        Long aliceReview = save(alice, Sentiment.LIKE, 4).review().id();
        Long bobReview = save(bob, Sentiment.LIKE, 5).review().id();
        Long carolReview = save(carol, Sentiment.DISLIKE, 1).review().id();

        assertThat(reviewIds(null, null)).containsExactly(carolReview, bobReview, aliceReview);
        assertThat(reviewIds(Sentiment.LIKE, ReviewSort.LATEST)).containsExactly(bobReview, aliceReview);
        assertThat(reviewIds(null, ReviewSort.SCORE_HIGH)).containsExactly(bobReview, aliceReview, carolReview);
        assertThat(reviewIds(null, ReviewSort.SCORE_LOW)).containsExactly(carolReview, aliceReview, bobReview);
    }

    @Test
    @DisplayName("같은 별점이면 최신 후기가 먼저 온다")
    void 같은_별점() {
        Long aliceReview = save(alice, Sentiment.LIKE, 5).review().id();
        Long bobReview = save(bob, Sentiment.LIKE, 5).review().id();

        assertThat(reviewIds(null, ReviewSort.SCORE_HIGH)).containsExactly(bobReview, aliceReview);
    }

    @Test
    @DisplayName("후기 목록에 작성자 닉네임과 내 후기인지를 담는다")
    void 후기_작성자() {
        save(alice, Sentiment.LIKE, 5);

        RatingReviewResponse seenByAlice = ratingService.getReviews(
                new RatingReviewQuery(contentId, null, null, alice, 0, 20)).content().get(0);
        RatingReviewResponse seenByGuest = ratingService.getReviews(
                new RatingReviewQuery(contentId, null, null, null, 0, 20)).content().get(0);

        assertThat(seenByAlice.authorNickname()).isEqualTo("앨리스");
        assertThat(seenByAlice.mine()).isTrue();
        assertThat(seenByGuest.mine()).isFalse();
    }

    @Test
    @DisplayName("숨긴 콘텐츠에는 후기를 쓰거나 볼 수 없다 (RATING_CONTENT_NOT_FOUND)")
    void 숨긴_콘텐츠() {
        ratingService.changeContentVisibility(contentId, false);

        for (Runnable call : List.<Runnable>of(
                () -> save(alice, Sentiment.LIKE, 5),
                () -> ratingService.getReviews(new RatingReviewQuery(contentId, null, null, null, 0, 20)))) {
            assertThatThrownBy(call::run)
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(RatingErrorCode.RATING_CONTENT_NOT_FOUND);
        }
        assertThat(pointService.getBalance(alice).balance()).isZero();
    }

    @Test
    @DisplayName("별점이 1~5가 아니면 저장하지 않는다")
    void 잘못된_별점() {
        assertThatThrownBy(() -> save(alice, Sentiment.LIKE, 6)).isInstanceOf(IllegalArgumentException.class);
        assertThat(ratingService.getReviews(new RatingReviewQuery(contentId, null, null, null, 0, 20))
                .totalElements()).isZero();
    }

    @Test
    @DisplayName("후기 공감은 한 사람당 한 번이고, 공감 수와 내가 공감했는지를 보여 준다")
    void 후기_공감() {
        Long reviewId = save(alice, Sentiment.LIKE, 5).review().id();

        ratingService.likeReview(reviewId, bob);
        ratingService.likeReview(reviewId, bob);
        ratingService.likeReview(reviewId, carol);

        RatingReviewResponse seenByBob = ratingService.getReviews(
                new RatingReviewQuery(contentId, null, null, bob, 0, 20)).content().get(0);
        assertThat(seenByBob.likeCount()).isEqualTo(2);
        assertThat(seenByBob.likedByMe()).isTrue();

        RatingReviewResponse seenByGuest = ratingService.getReviews(
                new RatingReviewQuery(contentId, null, null, null, 0, 20)).content().get(0);
        assertThat(seenByGuest.likeCount()).isEqualTo(2);
        assertThat(seenByGuest.likedByMe()).isFalse();
    }

    @Test
    @DisplayName("공감을 취소하면 공감 수가 줄고, 공감하지 않은 후기를 취소해도 오류가 나지 않는다")
    void 후기_공감_취소() {
        Long reviewId = save(alice, Sentiment.LIKE, 5).review().id();
        ratingService.likeReview(reviewId, bob);

        ratingService.unlikeReview(reviewId, bob);
        ratingService.unlikeReview(reviewId, bob);

        RatingReviewResponse review = ratingService.getReviews(
                new RatingReviewQuery(contentId, null, null, bob, 0, 20)).content().get(0);
        assertThat(review.likeCount()).isZero();
        assertThat(review.likedByMe()).isFalse();
    }

    @Test
    @DisplayName("공감 많은 순으로 정렬하고, 공감 수가 같으면 최신 후기가 먼저 온다")
    void 공감순_정렬() {
        Long aliceReview = save(alice, Sentiment.LIKE, 5).review().id();
        Long bobReview = save(bob, Sentiment.DISLIKE, 2).review().id();
        Long carolReview = save(carol, Sentiment.LIKE, 4).review().id();
        ratingService.likeReview(bobReview, alice);
        ratingService.likeReview(bobReview, carol);
        ratingService.likeReview(aliceReview, bob);

        assertThat(reviewIds(null, ReviewSort.LIKES)).containsExactly(bobReview, aliceReview, carolReview);
        assertThat(reviewIds(Sentiment.LIKE, ReviewSort.LIKES)).containsExactly(aliceReview, carolReview);
        assertThat(ratingService.getReviews(new RatingReviewQuery(contentId, null, ReviewSort.LIKES, null, 0, 2))
                .totalElements()).as("페이지 나눔에도 전체 개수는 그대로").isEqualTo(3);
    }

    @Test
    @DisplayName("없는 후기나 숨긴 콘텐츠의 후기에 공감하면 RATING_REVIEW_NOT_FOUND")
    void 공감_대상_없음() {
        Long reviewId = save(alice, Sentiment.LIKE, 5).review().id();
        ratingService.changeContentVisibility(contentId, false);

        for (Long target : List.of(999_999L, reviewId)) {
            assertThatThrownBy(() -> ratingService.likeReview(target, bob))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(RatingErrorCode.RATING_REVIEW_NOT_FOUND);
        }
    }

    @Test
    @DisplayName("후기를 수정해도 받은 공감은 그대로 남는다")
    void 수정_후_공감() {
        Long reviewId = save(alice, Sentiment.LIKE, 5).review().id();
        ratingService.likeReview(reviewId, bob);

        RatingReviewSaveResult updated = save(alice, Sentiment.DISLIKE, 1);

        assertThat(updated.review().likeCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("후기를 수정하면 응답의 수정 시각이 DB에 저장된 새 수정 시각과 같다")
    void 수정_시각() throws InterruptedException {
        RatingReviewSaveResult created = save(alice, Sentiment.LIKE, 5);
        entityManager.flush();
        Thread.sleep(10); // 수정 시각이 처음 값과 달라지도록 잠깐 기다린다

        RatingReviewSaveResult updated = save(alice, Sentiment.DISLIKE, 1);
        entityManager.clear();

        LocalDateTime saved = ratingRepository.findById(updated.review().id()).orElseThrow().getUpdatedAt();
        assertThat(updated.review().updatedAt()).isEqualTo(saved);
        assertThat(updated.review().updatedAt()).isAfter(created.review().updatedAt());
    }
}
