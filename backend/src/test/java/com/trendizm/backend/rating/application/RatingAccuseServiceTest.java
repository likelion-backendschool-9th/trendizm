package com.trendizm.backend.rating.application;

import com.trendizm.backend.accuse.application.dto.RatingsReviewAccusesResponse;
import com.trendizm.backend.rating.application.dto.command.RatingReviewQuery;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.accuse.application.exception.AccuseErrorCode;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.rating.application.dto.command.CreateRatingAccuseCommand;
import com.trendizm.backend.rating.application.dto.command.RegisterRatingContentCommand;
import com.trendizm.backend.rating.application.dto.command.SaveRatingReviewCommand;
import com.trendizm.backend.rating.application.exception.RatingErrorCode;
import com.trendizm.backend.rating.application.port.RatingAccuseService;
import com.trendizm.backend.rating.application.port.RatingService;
import com.trendizm.backend.rating.domain.entity.Rating;
import com.trendizm.backend.rating.domain.enums.Sentiment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 후기 신고. 신고 저장 규칙(사유·중복 등)은 AccuseServiceTest에서 본다 */
@SpringBootTest
@Transactional
class RatingAccuseServiceTest {

    @Autowired
    private RatingAccuseService ratingAccuseService;

    @Autowired
    private RatingService ratingService;

    @Autowired
    private MemberService memberService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long contentId;
    private Long writer;
    private Long reporter;
    private Long reviewId;

    /** 공개 콘텐츠 하나에 writer가 쓴 후기 하나 */
    @BeforeEach
    void setUp() {
        contentId = ratingService.registerContent(new RegisterRatingContentCommand("drama",
                "ongoing", "드라마", null, null, null, null, null)).id();
        writer = memberService.register(new RegisterMemberCommand("writer@test.com", "encoded", "작성자", false));
        reporter = memberService.register(new RegisterMemberCommand("reporter@test.com", "encoded", "신고자", false));
        reviewId = ratingService.saveReview(new SaveRatingReviewCommand(contentId, writer, Sentiment.DISLIKE, 1,
                "제목", "본문", null, null)).review().id();
    }

    private CreateRatingAccuseCommand command(Long targetId, Long userId) {
        return new CreateRatingAccuseCommand(targetId, userId, "hate", "비하 표현");
    }

    private long allAccuses() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM accuses", Long.class);
    }

    private static void assertError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(code);
    }

    @Test
    @DisplayName("후기를 신고하면 대상은 ratings 테이블(Rating.TABLE_NAME), 신고받은 회원은 후기 작성자로 저장된다")
    void 후기_신고() {
        RatingsReviewAccusesResponse saved = ratingAccuseService.accuseReview(command(reviewId, reporter));

        assertThat(Rating.TABLE_NAME).isEqualTo("ratings");
        assertThat(saved.reason()).isEqualTo("hate");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM accuses WHERE target = 'ratings' AND target_id = ? AND user_id = ? AND target_user_id = ?",
                Long.class, reviewId, reporter, writer)).isEqualTo(1);
    }

    @Test
    @DisplayName("후기 신고는 신고 당시 본문을 남기고, 작성자가 그 뒤에 다시 저장해 고쳐도 남긴 글은 바뀌지 않는다")
    void 후기_신고_당시_글() {
        ratingAccuseService.accuseReview(command(reviewId, reporter));
        ratingService.saveReview(new SaveRatingReviewCommand(contentId, writer, Sentiment.LIKE, 5,
                "고친 제목", "고친 본문", null, null));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT target_content FROM accuses WHERE target = 'ratings' AND target_id = ? AND user_id = ?",
                String.class, reviewId, reporter)).isEqualTo("본문");
    }

    @Test
    @DisplayName("내용을 가린 후기(경고문)도 신고할 수 있다")
    void 가린_후기_신고() {
        ratingService.saveReview(new SaveRatingReviewCommand(contentId, writer, Sentiment.DISLIKE, 1,
                "제목", "본문", null, "결말 포함"));

        ratingAccuseService.accuseReview(command(reviewId, reporter));

        assertThat(allAccuses()).isEqualTo(1);
    }

    @Test
    @DisplayName("후기 작성자는 자기 후기를 신고할 수 없다 (ACCUSE_OWN_TARGET)")
    void 자기_후기_신고() {
        assertError(() -> ratingAccuseService.accuseReview(command(reviewId, writer)), AccuseErrorCode.ACCUSE_OWN_TARGET);
        assertThat(allAccuses()).isZero();
    }

    @Test
    @DisplayName("없는 후기와, 관리자가 숨긴 콘텐츠의 후기는 RATING_REVIEW_NOT_FOUND")
    void 없는_후기_신고() {
        assertError(() -> ratingAccuseService.accuseReview(command(-1L, reporter)), RatingErrorCode.RATING_REVIEW_NOT_FOUND);

        ratingService.changeContentVisibility(contentId, false);

        assertError(() -> ratingAccuseService.accuseReview(command(reviewId, reporter)),
                RatingErrorCode.RATING_REVIEW_NOT_FOUND);
        assertThat(allAccuses()).isZero();
    }

    @Test
    @DisplayName("같은 후기를 다시 신고하면 accuse의 ACCUSE_ALREADY_EXISTS가 그대로 나간다")
    void 중복_신고() {
        ratingAccuseService.accuseReview(command(reviewId, reporter));

        assertError(() -> ratingAccuseService.accuseReview(new CreateRatingAccuseCommand(reviewId, reporter, "ad", null)),
                AccuseErrorCode.ACCUSE_ALREADY_EXISTS);
    }

    @Test
    @DisplayName("신고한 후기는 신고한 회원에게만 accusedByMe가 true로 보인다")
    void 내가_신고했는지() {
        ratingAccuseService.accuseReview(command(reviewId, reporter));

        assertThat(ratingService.getReviews(new RatingReviewQuery(contentId, null, null, reporter, 0, 20)).content())
                .singleElement().satisfies(review -> assertThat(review.accusedByMe()).isTrue());
        assertThat(ratingService.getReviews(new RatingReviewQuery(contentId, null, null, writer, 0, 20)).content())
                .singleElement().satisfies(review -> assertThat(review.accusedByMe()).isFalse());
        assertThat(ratingService.getReviews(new RatingReviewQuery(contentId, null, null, null, 0, 20)).content())
                .singleElement().satisfies(review -> assertThat(review.accusedByMe()).isFalse());
    }
}
