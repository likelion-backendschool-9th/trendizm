package com.trendizm.backend.item.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.item.application.dto.ItemPreviewResponse;
import com.trendizm.backend.item.application.dto.ItemRecommendationsResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.dto.command.ItemQuestionQuery;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import com.trendizm.backend.member.application.dto.FurtherQuestionResponse;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.event.MemberAnonymizedEvent;
import com.trendizm.backend.member.application.port.MemberFurtherService;
import com.trendizm.backend.member.application.port.MemberService;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

/** 추천 아이템 등록자 연령대·성별 복사 (#8). 질문·선택지는 운영과 같은 SQL로 넣는다 */
@SpringBootTest
@Sql(scripts = "classpath:db/further-questions.sql")
@Transactional
class ItemTargetProfileTest {

    @Autowired private ItemService itemService;
    @Autowired private MemberService memberService;
    @Autowired private MemberFurtherService furtherService;
    @Autowired private ApplicationEventPublisher eventPublisher;
    @Autowired private JdbcTemplate jdbcTemplate;

    private final Map<List<String>, Long> options = new HashMap<>();
    private int sequence;
    private Long asker;
    private Long questionId;

    @BeforeEach
    void setUp() {
        asker = member();
        for (FurtherQuestionResponse question : furtherService.getFurther(asker).questions()) {
            question.options().forEach(option -> options.put(List.of(question.code(), option.label()), option.id()));
        }
        questionId = itemService.createQuestion(
                new CreateItemQuestionCommand(asker, ItemSubcategory.CLOTHING, "양말 추천해주세요", "따뜻한 양말")).id();
    }

    private Long member() {
        sequence++;
        return memberService.register(new RegisterMemberCommand("tp" + sequence + "@test.com", "encoded",
                "등록자" + sequence, false));
    }

    /** 고를 값을 "항목:이름"으로 받는다. 예: "ageGroup:20대 초반" */
    private void answer(Long memberId, String... answers) {
        furtherService.saveFurther(memberId, Arrays.stream(answers)
                .map(value -> options.get(List.of(value.split(":", 2))))
                .toList());
    }

    private ItemRecommendationsResponse recommend(Long userId) {
        return itemService.createRecommendation(new CreateItemCommand(questionId, userId, "포근 양말", null, null,
                null, "정말 따뜻해요", null, null, List.of(ItemAdDisclosure.NONE)));
    }

    @Test
    @DisplayName("등록할 때 등록자 연령대·성별을 복사하고, 목록 미리보기에도 나온다")
    void 복사() {
        Long recommender = member();
        answer(recommender, "ageGroup:20대 초반", "gender:여성", "mbti:ENFP");

        ItemRecommendationsResponse item = recommend(recommender);

        assertThat(item.targetAgeGroup()).isEqualTo("20대 초반");
        assertThat(item.targetGender()).isEqualTo("여성");
        List<ItemPreviewResponse> previews = itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 20))
                .content().stream()
                .filter(question -> question.id().equals(questionId))
                .findFirst().orElseThrow()
                .topRecommendations();
        assertThat(previews).extracting(ItemPreviewResponse::targetAgeGroup).containsExactly("20대 초반");
    }

    @Test
    @DisplayName("답하지 않았거나 \"선택 안 함\"·\"응답하지 않음\"을 골랐으면 null")
    void 답_없음() {
        Long silent = member();
        Long declined = member();
        answer(declined, "ageGroup:선택 안 함", "gender:응답하지 않음");

        assertThat(recommend(silent).targetAgeGroup()).isNull();
        ItemRecommendationsResponse item = recommend(declined);
        assertThat(item.targetAgeGroup()).isNull();
        assertThat(item.targetGender()).isNull();
    }

    @Test
    @DisplayName("등록한 뒤 회원이 사용자화 정보를 바꿔도 이미 등록한 아이템의 값은 그대로다")
    void 등록_때_값() {
        Long recommender = member();
        answer(recommender, "ageGroup:20대 초반");
        Long itemId = recommend(recommender).id();

        answer(recommender, "ageGroup:30대");

        assertThat(itemService.getRecommendations(questionId, asker).stream()
                .filter(item -> item.id().equals(itemId))
                .findFirst().orElseThrow()
                .targetAgeGroup()).isEqualTo("20대 초반");
    }

    @Test
    @DisplayName("탈퇴 회원을 익명화하면(MemberAnonymizedEvent) 그 회원 추천 아이템의 연령대·성별을 비운다. 숨긴 아이템도 비우고, 다른 회원 것은 그대로다")
    void 익명화() {
        Long leaver = member();
        Long other = member();
        answer(leaver, "ageGroup:20대 초반", "gender:여성");
        answer(other, "ageGroup:30대", "gender:남성");
        Long shown = recommend(leaver).id();
        Long hidden = recommend(leaver).id();
        itemService.changeRecommendationVisibility(hidden, false);
        Long kept = recommend(other).id();

        eventPublisher.publishEvent(new MemberAnonymizedEvent(leaver));

        List<ItemRecommendationsResponse> items = itemService.getRecommendations(questionId, asker);
        ItemRecommendationsResponse leaverItem = items.stream().filter(item -> item.id().equals(shown)).findFirst().orElseThrow();
        assertThat(leaverItem.targetAgeGroup()).isNull();
        assertThat(leaverItem.targetGender()).isNull();
        ItemRecommendationsResponse otherItem = items.stream().filter(item -> item.id().equals(kept)).findFirst().orElseThrow();
        assertThat(otherItem.targetAgeGroup()).isEqualTo("30대");
        assertThat(otherItem.targetGender()).isEqualTo("남성");
        assertThat(hiddenTarget(hidden)).isNull();
    }

    /** 숨긴 아이템은 목록에 없어서 칼럼을 직접 읽는다 */
    private String hiddenTarget(Long itemId) {
        return jdbcTemplate.queryForObject("SELECT target_age_group FROM items WHERE id = ?", String.class, itemId);
    }
}
