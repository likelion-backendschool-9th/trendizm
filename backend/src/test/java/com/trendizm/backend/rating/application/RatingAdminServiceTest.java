package com.trendizm.backend.rating.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.rating.application.dto.RatingContentAdminSummaryResponse;
import com.trendizm.backend.rating.application.dto.RatingParticipantsResponse;
import com.trendizm.backend.rating.application.dto.command.RegisterRatingContentCommand;
import com.trendizm.backend.rating.application.dto.command.SaveRatingReviewCommand;
import com.trendizm.backend.rating.application.exception.RatingErrorCode;
import com.trendizm.backend.rating.application.port.RatingAdminService;
import com.trendizm.backend.rating.application.port.RatingService;
import com.trendizm.backend.rating.domain.enums.Sentiment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 호불호 평점 관리의 콘텐츠 조회 (#168). 다른 테스트의 콘텐츠와 섞이지 않게 목록은 제목에 KEY를 넣어 찾는다 */
@SpringBootTest
@Transactional
class RatingAdminServiceTest {

    private static final String KEY = "관리자평점";

    @Autowired private RatingAdminService ratingAdminService;
    @Autowired private RatingService ratingService;
    @Autowired private MemberService memberService;

    private Long popular;
    private Long hidden;
    private Long empty;
    private Long game;
    private Long m1;
    private Long m2;
    private Long m3;
    private Long hiddenReviewer;
    private Long popularLike;
    private Long hiddenReview;
    private Long gameReview;

    /**
     * popular(드라마): 좋아요 2 + 싫어요 1, 숨긴 좋아요 후기 1 / hidden(드라마, 숨긴 콘텐츠): 좋아요 1 /
     * empty(드라마): 후기 없음 / game(게임): 좋아요 1
     */
    @BeforeEach
    void setUp() {
        m1 = member("m1");
        m2 = member("m2");
        m3 = member("m3");
        hiddenReviewer = member("m4");
        popular = content("drama", "인기 드라마");
        hidden = content("drama", "숨긴 드라마");
        empty = content("drama", "후기 없는 드라마");
        game = content("mobile", "모바일 게임");

        popularLike = review(popular, m1, Sentiment.LIKE);
        review(popular, m2, Sentiment.LIKE);
        review(popular, m3, Sentiment.DISLIKE);
        hiddenReview = review(popular, hiddenReviewer, Sentiment.LIKE);
        ratingService.changeReviewVisibility(hiddenReview, false);
        review(hidden, m1, Sentiment.LIKE);
        ratingService.changeContentVisibility(hidden, false);
        gameReview = review(game, m1, Sentiment.LIKE);
    }

    private Long member(String id) {
        return memberService.register(new RegisterMemberCommand(id + "@test.com", "encoded", id + "닉", false));
    }

    private Long content(String subcategory, String title) {
        return ratingService.registerContent(new RegisterRatingContentCommand(subcategory, "ongoing",
                KEY + " " + title, null, null, null, null, null)).id();
    }

    private Long review(Long contentId, Long userId, Sentiment sentiment) {
        return ratingService.saveReview(new SaveRatingReviewCommand(contentId, userId, sentiment, 3, "제목", "본문",
                null, null)).review().id();
    }

    private Map<Long, RatingContentAdminSummaryResponse> contents(String visibility, String category) {
        return ratingAdminService.getContents(visibility, category, KEY, 0, 20).content().stream()
                .collect(Collectors.toMap(RatingContentAdminSummaryResponse::id, content -> content));
    }

    private static void assertError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(code);
    }

    @Test
    @DisplayName("목록은 숨긴 콘텐츠도 주고, 좋아요·싫어요는 공개 후기만 센다")
    void 목록() {
        Map<Long, RatingContentAdminSummaryResponse> all = contents("all", null);

        assertThat(all).containsOnlyKeys(popular, hidden, empty, game);
        assertThat(all.get(popular).likeCount()).isEqualTo(2);
        assertThat(all.get(popular).dislikeCount()).isEqualTo(1);
        assertThat(all.get(popular).visibility()).isEqualTo("public");
        assertThat(all.get(popular).statusLabel()).isEqualTo("방영중");
        assertThat(all.get(hidden).visibility()).isEqualTo("hidden");
        assertThat(all.get(hidden).likeCount()).isEqualTo(1);
        assertThat(all.get(empty).likeCount()).isZero();
        assertThat(all.get(game).category()).isEqualTo("game");
        assertThat(all.values()).allSatisfy(content -> assertThat(content.createdAt()).isNotNull());
    }

    @Test
    @DisplayName("공개 상태·대분류·제목으로 거른다. 대소문자와 앞뒤 공백은 무시한다")
    void 필터() {
        assertThat(contents("hidden", null)).containsOnlyKeys(hidden);
        assertThat(contents(" PUBLIC ", "media")).containsOnlyKeys(popular, empty);
        assertThat(contents("all", "game")).containsOnlyKeys(game);
        assertThat(ratingAdminService.getContents("all", null, " " + KEY + " 인기 ", 0, 20).content())
                .extracting(RatingContentAdminSummaryResponse::id).containsExactly(popular);
    }

    @Test
    @DisplayName("없는 공개 상태·대분류는 400 에러 코드로 막는다")
    void 잘못된_필터() {
        assertError(() -> ratingAdminService.getContents("deleted", null, null, 0, 20),
                RatingErrorCode.RATING_INVALID_VISIBILITY_FILTER);
        assertError(() -> ratingAdminService.getContents(null, null, null, 0, 20),
                RatingErrorCode.RATING_INVALID_VISIBILITY_FILTER);
        assertError(() -> ratingAdminService.getContents("all", "drama", null, 0, 20),
                RatingErrorCode.RATING_INVALID_CATEGORY);
    }

    @Test
    @DisplayName("참여도 순위는 공개 콘텐츠를 참여자 많은 순으로 주고, 숨긴 콘텐츠와 참여자 없는 콘텐츠는 넣지 않는다")
    void 참여도_순위() {
        List<Long> ranking = ratingAdminService.getTopContents(10).stream()
                .map(RatingContentAdminSummaryResponse::id).toList();

        assertThat(ranking).contains(popular, game).doesNotContain(hidden, empty);
        assertThat(ranking.indexOf(popular)).isLessThan(ranking.indexOf(game));
    }

    @Test
    @DisplayName("후기 id → 콘텐츠 id: 고른 콘텐츠의 후기만 주고(숨긴 후기 포함) 없는 id는 빠진다. 1,000개 넘게 넘겨도 나눠 조회한다")
    void 후기_콘텐츠_id() {
        List<Long> reviewIds = new ArrayList<>(LongStream.rangeClosed(-1_500, -1).boxed().toList());
        reviewIds.add(popularLike);
        reviewIds.add(hiddenReview);
        reviewIds.add(gameReview);

        Map<Long, Long> result = ratingAdminService.getReviewContentIds(reviewIds, List.of(popular, empty));

        assertThat(result).containsOnly(Map.entry(popularLike, popular), Map.entry(hiddenReview, popular));
        assertThat(ratingAdminService.getReviewContentIds(List.of(), List.of(popular))).isEmpty();
    }

    @Test
    @DisplayName("참여자는 공개 후기를 남긴 회원을 좋아요·싫어요로 나눠 주고, 숨긴 콘텐츠도 된다")
    void 참여자() {
        RatingParticipantsResponse participants = ratingAdminService.getParticipants(popular);

        assertThat(participants.likeUserIds()).containsExactlyInAnyOrder(m1, m2);
        assertThat(participants.dislikeUserIds()).containsExactly(m3);
        assertThat(ratingAdminService.getParticipants(hidden).likeUserIds()).containsExactly(m1);
        assertThat(ratingAdminService.getParticipants(empty).likeUserIds()).isEmpty();
        assertError(() -> ratingAdminService.getParticipants(-1L), RatingErrorCode.RATING_CONTENT_NOT_FOUND);
    }
}
