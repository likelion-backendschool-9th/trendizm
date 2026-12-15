package com.trendizm.backend.rating.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.member.application.dto.FurtherQuestionResponse;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberFurtherService;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.rating.application.dto.RatingAudienceResponse;
import com.trendizm.backend.rating.application.dto.command.RatingAudienceQuery;
import com.trendizm.backend.rating.application.dto.command.RegisterRatingContentCommand;
import com.trendizm.backend.rating.application.dto.command.SaveRatingReviewCommand;
import com.trendizm.backend.rating.application.exception.RatingErrorCode;
import com.trendizm.backend.rating.application.port.RatingService;
import com.trendizm.backend.rating.domain.enums.Sentiment;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

/** 평점 상세의 공통 특성 TOP5 (#11). 질문·선택지는 운영과 같은 SQL로 넣는다 */
@SpringBootTest
@Sql(scripts = "classpath:db/further-questions.sql")
@Transactional
class RatingAudienceServiceTest {

    @Autowired private RatingService ratingService;
    @Autowired private MemberService memberService;
    @Autowired private MemberFurtherService furtherService;

    private final Map<List<String>, Long> options = new HashMap<>();
    private int sequence;
    private Long contentId;

    @BeforeEach
    void setUp() {
        Long reader = member();
        for (FurtherQuestionResponse question : furtherService.getFurther(reader).questions()) {
            question.options().forEach(option -> options.put(List.of(question.code(), option.label()), option.id()));
        }
        contentId = ratingService.registerContent(new RegisterRatingContentCommand("movie", "ongoing",
                "공통 특성 영화", null, null, null, null, null)).id();
    }

    private Long member() {
        sequence++;
        return memberService.register(new RegisterMemberCommand("aud" + sequence + "@test.com", "encoded",
                "특성회원" + sequence, false));
    }

    /** 고를 값을 "항목:이름"으로 받는다. 예: "ageGroup:20대 초반" */
    private Long memberWith(String... answers) {
        Long id = member();
        furtherService.saveFurther(id, Arrays.stream(answers)
                .map(answer -> options.get(List.of(answer.split(":", 2))))
                .toList());
        return id;
    }

    private Long review(Long userId, Sentiment sentiment) {
        return ratingService.saveReview(new SaveRatingReviewCommand(contentId, userId, sentiment, 4, "제목", "본문",
                null, null)).review().id();
    }

    private static Map<String, String> values(RatingAudienceResponse audience) {
        Map<String, String> result = new LinkedHashMap<>();
        audience.traits().forEach(trait -> result.put(trait.code(), trait.value()));
        return result;
    }

    @Test
    @DisplayName("항목마다 가장 많은 회원이 고른 값을 준다. 한 명만 고른 값, 응답하지 않음, 다른 쪽(싫어요) 후기는 세지 않는다")
    void 공통_특성() {
        review(memberWith("ageGroup:20대 초반", "gender:여성", "hobbies:여행", "hobbies:독서"), Sentiment.LIKE);
        review(memberWith("ageGroup:20대 초반", "gender:여성", "hobbies:여행"), Sentiment.LIKE);
        review(memberWith("ageGroup:20대 초반", "gender:응답하지 않음", "hobbies:독서"), Sentiment.LIKE);
        review(memberWith("ageGroup:30대", "hobbies:여행"), Sentiment.LIKE);
        review(memberWith("ageGroup:40대", "mbti:ENFP"), Sentiment.LIKE);
        for (int i = 0; i < 3; i++) {
            review(memberWith("ageGroup:50대 이상"), Sentiment.DISLIKE);
        }

        RatingAudienceResponse audience = ratingService.getAudience(new RatingAudienceQuery(contentId, Sentiment.LIKE));

        assertThat(audience.participants()).isEqualTo(5);
        assertThat(audience.enough()).isTrue();
        assertThat(audience.traits()).extracting(RatingAudienceResponse.Trait::code)
                .containsExactly("ageGroup", "gender", "mbti", "occupation", "hobbies");
        // 취미는 여행 3명·독서 2명이라 여행. MBTI는 한 명만 골라서, 직업은 아무도 안 골라서 null
        assertThat(audience.traits()).extracting(RatingAudienceResponse.Trait::value)
                .containsExactly("20대 초반", "여성", null, null, "여행");
    }

    @Test
    @DisplayName("회원 수가 같으면 값 이름순으로 하나를 고른다(결과가 매번 같다)")
    void 동점() {
        review(memberWith("ageGroup:30대"), Sentiment.LIKE);
        review(memberWith("ageGroup:30대"), Sentiment.LIKE);
        review(memberWith("ageGroup:20대 초반"), Sentiment.LIKE);
        review(memberWith("ageGroup:20대 초반"), Sentiment.LIKE);
        review(member(), Sentiment.LIKE);

        RatingAudienceResponse audience = ratingService.getAudience(new RatingAudienceQuery(contentId, Sentiment.LIKE));

        assertThat(values(audience).get("ageGroup")).isEqualTo("20대 초반");
    }

    @Test
    @DisplayName("회원이 5명보다 적으면 값을 모두 숨긴다. 숨긴 후기와 탈퇴한 회원은 회원 수에서도 뺀다")
    void 표본_부족() {
        List<Long> reviews = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            reviews.add(review(memberWith("ageGroup:20대 초반"), Sentiment.LIKE));
        }
        Long withdrawn = memberWith("ageGroup:20대 초반");
        review(withdrawn, Sentiment.LIKE);
        memberService.withdraw(withdrawn, "encoded", Instant.now());
        Long hiddenReview = review(memberWith("ageGroup:20대 초반"), Sentiment.LIKE);
        ratingService.changeReviewVisibility(hiddenReview, false);

        RatingAudienceResponse audience = ratingService.getAudience(new RatingAudienceQuery(contentId, Sentiment.LIKE));

        assertThat(audience.participants()).isEqualTo(4);
        assertThat(audience.minParticipants()).isEqualTo(5);
        assertThat(audience.enough()).isFalse();
        assertThat(audience.traits()).hasSize(5).allSatisfy(trait -> assertThat(trait.value()).isNull());
    }

    @Test
    @DisplayName("숨긴 콘텐츠면 RATING_CONTENT_NOT_FOUND")
    void 숨긴_콘텐츠() {
        ratingService.changeContentVisibility(contentId, false);

        assertThatThrownBy(() -> ratingService.getAudience(new RatingAudienceQuery(contentId, Sentiment.LIKE)))
                .isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode())
                .isEqualTo(RatingErrorCode.RATING_CONTENT_NOT_FOUND);
    }
}
