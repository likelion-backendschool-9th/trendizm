package com.trendizm.backend.admin.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.admin.application.dto.AdminRatingTraitResponse;
import com.trendizm.backend.admin.application.dto.AdminRatingsContentTraitsResponse;
import com.trendizm.backend.admin.application.dto.AdminRatingsContentsResponse;
import com.trendizm.backend.admin.application.dto.AdminRatingsRankingResponse;
import com.trendizm.backend.admin.application.port.AdminRatingService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.member.application.dto.FurtherQuestionResponse;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberFurtherService;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.rating.application.dto.command.CreateRatingAccuseCommand;
import com.trendizm.backend.rating.application.dto.command.RegisterRatingContentCommand;
import com.trendizm.backend.rating.application.dto.command.SaveRatingReviewCommand;
import com.trendizm.backend.rating.application.exception.RatingErrorCode;
import com.trendizm.backend.rating.application.port.RatingAccuseService;
import com.trendizm.backend.rating.application.port.RatingService;
import com.trendizm.backend.rating.domain.enums.Sentiment;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 호불호 평점 관리 (#168). 질문·선택지는 운영과 같은 SQL로 넣고, 목록은 제목에 KEY를 넣어 찾는다 */
@SpringBootTest
@Sql(scripts = "classpath:db/further-questions.sql")
@Transactional
class AdminRatingServiceTest {

    private static final String KEY = "관리자평점연결";

    @Autowired private AdminRatingService adminRatingService;
    @Autowired private RatingService ratingService;
    @Autowired private RatingAccuseService ratingAccuseService;
    @Autowired private MemberService memberService;
    @Autowired private MemberFurtherService furtherService;

    private final Map<List<String>, Long> options = new HashMap<>();
    private int sequence;
    private Long contentId;
    private Long quietId;
    private Long likeReview;
    private Long handledReview;

    /**
     * contentId: 좋아요 3명(20대 초반 2명·30대 1명, 취미 여행·독서 각 1명), 싫어요 1명(답 없음).
     * likeReview에 처리 대기 신고 2개, handledReview는 신고 뒤 숨겨 신고가 닫혔다. quietId: 신고 없는 콘텐츠
     */
    @BeforeEach
    void setUp() {
        Long reader = member();
        for (FurtherQuestionResponse question : furtherService.getFurther(reader).questions()) {
            question.options().forEach(option -> options.put(List.of(question.code(), option.label()), option.id()));
        }
        contentId = content("인기 영화");
        quietId = content("조용한 영화");

        Long fan1 = memberWith("ageGroup:20대 초반", "hobbies:여행");
        Long fan2 = memberWith("ageGroup:20대 초반", "hobbies:독서", "gender:응답하지 않음");
        Long fan3 = memberWith("ageGroup:30대");
        Long hater = member();
        Long hidden = memberWith("ageGroup:40대");
        likeReview = review(contentId, fan1, Sentiment.LIKE);
        review(contentId, fan2, Sentiment.LIKE);
        review(contentId, fan3, Sentiment.LIKE);
        review(contentId, hater, Sentiment.DISLIKE);
        handledReview = review(contentId, hidden, Sentiment.LIKE);
        review(quietId, fan1, Sentiment.LIKE);

        accuse(likeReview, hater);
        accuse(likeReview, fan2);
        accuse(handledReview, hater);
        // 숨기면 그 후기의 대기 신고가 닫힌다
        ratingService.changeReviewVisibility(handledReview, false);
    }

    private Long member() {
        sequence++;
        return memberService.register(new RegisterMemberCommand("ar" + sequence + "@test.com", "encoded",
                "평점회원" + sequence, false));
    }

    /** 고를 값을 "항목:이름"으로 받는다. 예: "ageGroup:20대 초반" */
    private Long memberWith(String... answers) {
        Long id = member();
        furtherService.saveFurther(id, Arrays.stream(answers)
                .map(answer -> options.get(List.of(answer.split(":", 2))))
                .toList());
        return id;
    }

    private Long content(String title) {
        return ratingService.registerContent(new RegisterRatingContentCommand("movie", "ongoing",
                KEY + " " + title, null, null, null, null, null)).id();
    }

    private Long review(Long content, Long userId, Sentiment sentiment) {
        return ratingService.saveReview(new SaveRatingReviewCommand(content, userId, sentiment, 4, "제목", "본문",
                null, null)).review().id();
    }

    private void accuse(Long reviewId, Long userId) {
        ratingAccuseService.accuseReview(new CreateRatingAccuseCommand(reviewId, userId, "hate", null));
    }

    @Test
    @DisplayName("목록의 신고 수는 그 콘텐츠 후기에 걸린 처리 대기 신고 수다. 처리된 신고는 세지 않는다")
    void 목록_신고_수() {
        List<AdminRatingsContentsResponse> contents =
                adminRatingService.getContents("all", null, KEY, 0, 20).content();

        assertThat(contents).extracting(AdminRatingsContentsResponse::id).containsExactly(quietId, contentId);
        AdminRatingsContentsResponse popular = contents.get(1);
        assertThat(popular.openAccuseCount()).isEqualTo(2);
        assertThat(popular.likeCount()).isEqualTo(3);
        assertThat(popular.dislikeCount()).isEqualTo(1);
        assertThat(popular.participantCount()).isEqualTo(4);
        assertThat(popular.createdAt()).isNotNull();
        assertThat(contents.get(0).openAccuseCount()).isZero();
    }

    @Test
    @DisplayName("검색어 앞뒤의 줄바꿈 없는 공백(NBSP)·폭 없는 공백·BOM·한글 채움 문자·점자 빈칸은 지우고 찾는다(복사해 붙인 제목)")
    void 검색어_앞뒤_보이지_않는_글자() {
        String pasted = "\u00A0\uFEFF" + KEY + " 조용한\u200B\u3000";

        assertThat(adminRatingService.getContents("all", null, pasted, 0, 20).content())
                .extracting(AdminRatingsContentsResponse::id).containsExactly(quietId);
        // 한글 채움 문자(ㅤ)·점자 빈칸도 보이지 않는 글자로 보고 지운다
        String filler = "\u3164" + KEY + " 조용한\u2800";
        assertThat(adminRatingService.getContents("all", null, filler, 0, 20).content())
                .extracting(AdminRatingsContentsResponse::id).containsExactly(quietId);
    }

    @Test
    @DisplayName("참여도 순위에도 처리 대기 신고 수를 붙인다")
    void 순위() {
        List<AdminRatingsRankingResponse> ranking = adminRatingService.getRanking();

        assertThat(ranking).extracting(AdminRatingsRankingResponse::id).containsSubsequence(contentId, quietId);
        assertThat(ranking.stream().filter(c -> c.id().equals(contentId)).findFirst().orElseThrow()
                .openAccuseCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("특성은 항목마다 가장 많은 값 하나다. 같으면 값 이름순이고, 답한 회원이 없으면 값 없이 0명이다")
    void 특성() {
        AdminRatingsContentTraitsResponse traits = adminRatingService.getTraits(contentId);

        assertThat(traits.likeCount()).isEqualTo(3);
        assertThat(traits.dislikeCount()).isEqualTo(1);
        assertThat(traits.like()).extracting(AdminRatingTraitResponse::attribute)
                .containsExactly("ageGroup", "gender", "mbti", "occupation", "hobbies");
        assertThat(traits.like()).extracting(AdminRatingTraitResponse::label)
                .containsExactly("연령대", "성별", "MBTI", "직업", "취미");
        assertThat(traits.like().get(0)).isEqualTo(new AdminRatingTraitResponse("ageGroup", "연령대", "20대 초반", 2));
        // "응답하지 않음"은 저장하지 않는다
        assertThat(traits.like().get(1)).isEqualTo(new AdminRatingTraitResponse("gender", "성별", null, 0));
        assertThat(traits.like().get(4)).isEqualTo(new AdminRatingTraitResponse("hobbies", "취미", "독서", 1));
        assertThat(traits.dislike()).allSatisfy(trait -> assertThat(trait.count()).isZero());
    }

    @Test
    @DisplayName("콘텐츠를 숨기고 풀 수 있고, 없는 콘텐츠는 RATING_CONTENT_NOT_FOUND")
    void 숨김() {
        adminRatingService.changeContentVisibility(quietId, true);
        assertThat(adminRatingService.getContents("hidden", null, KEY, 0, 20).content())
                .extracting(AdminRatingsContentsResponse::id).containsExactly(quietId);

        adminRatingService.changeContentVisibility(quietId, false);
        assertThat(adminRatingService.getContents("hidden", null, KEY, 0, 20).content()).isEmpty();

        assertThatThrownBy(() -> adminRatingService.changeContentVisibility(-1L, true))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(RatingErrorCode.RATING_CONTENT_NOT_FOUND);
        assertThatThrownBy(() -> adminRatingService.getTraits(-1L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(RatingErrorCode.RATING_CONTENT_NOT_FOUND);
    }
}
