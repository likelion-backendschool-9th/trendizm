package com.trendizm.backend.item.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.item.application.dto.ItemPreviewResponse;
import com.trendizm.backend.item.application.dto.ItemRecommendationsResponse;
import com.trendizm.backend.item.application.dto.ItemsResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemAccuseCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.dto.command.ItemQuestionQuery;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemAccuseService;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.entity.Item;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.point.application.port.PointService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 추천 아이템 관리자 숨김·숨김 해제 */
@SpringBootTest
@Transactional
class ItemVisibilityServiceTest {

    @Autowired
    private ItemService itemService;

    @Autowired
    private ItemAccuseService itemAccuseService;

    @Autowired
    private AccuseService accuseService;

    @Autowired
    private MemberService memberService;

    @Autowired
    private PointService pointService;

    private Long recommender;
    private Long viewer;
    private Long questionId;
    private Long hiddenId;
    private Long visibleId;

    /** 질문 글 하나에 추천 아이템 둘. viewer는 둘 중 hiddenId를 열람해 두었다(1000P 중 100P 사용) */
    @BeforeEach
    void setUp() {
        Long asker = memberService.register(new RegisterMemberCommand("asker@test.com", "encoded", "질문자", false));
        recommender = memberService.register(new RegisterMemberCommand("rec@test.com", "encoded", "추천자", false));
        viewer = memberService.register(new RegisterMemberCommand("viewer@test.com", "encoded", "열람자", false));
        questionId = itemService.createQuestion(
                new CreateItemQuestionCommand(asker, ItemSubcategory.CLOTHING, "양말 추천해주세요", "따뜻한 양말")).id();
        hiddenId = recommend("숨길 양말");
        visibleId = recommend("남는 양말");
        pointService.rewardForReview(viewer, 1L, 1000);
        itemService.unlockRecommendation(hiddenId, viewer);
    }

    private Long recommend(String title) {
        return itemService.createRecommendation(new CreateItemCommand(questionId, recommender, title, null, null,
                List.of(), "설명", null, null, List.of(ItemAdDisclosure.NONE))).id();
    }

    private List<Long> seenBy(Long viewerId) {
        return itemService.getRecommendations(questionId, viewerId).stream().map(ItemRecommendationsResponse::id).toList();
    }

    private ItemsResponse summary() {
        return itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 20)).content().stream()
                .filter(question -> question.id().equals(questionId)).findFirst().orElseThrow();
    }

    private static void assertNotFound(Runnable call) {
        assertThatThrownBy(call::run).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND);
    }

    @Test
    @DisplayName("숨긴 추천 아이템은 등록자와 이미 열람한 회원에게도 안 보이고, 미리보기와 추천 수에서도 빠진다")
    void 숨김() {
        itemService.changeRecommendationVisibility(hiddenId, false);

        assertThat(seenBy(null)).containsExactly(visibleId);
        assertThat(seenBy(viewer)).containsExactly(visibleId);
        assertThat(seenBy(recommender)).containsExactly(visibleId);
        assertThat(itemService.getQuestion(questionId, null).recommendationCount()).isEqualTo(1);
        assertThat(summary().recommendationCount()).isEqualTo(1);
        assertThat(summary().topRecommendations()).extracting(ItemPreviewResponse::id).containsExactly(visibleId);
    }

    @Test
    @DisplayName("숨긴 추천 아이템은 열람·추천해요·신고할 수 없고, 열람하려 해도 포인트를 쓰지 않는다")
    void 숨긴_아이템_동작() {
        itemService.changeRecommendationVisibility(hiddenId, false);
        itemService.changeRecommendationVisibility(visibleId, false);

        assertNotFound(() -> itemService.unlockRecommendation(visibleId, viewer));
        assertNotFound(() -> itemService.likeRecommendation(hiddenId, viewer));
        assertNotFound(() -> itemAccuseService.accuseRecommendation(
                new CreateItemAccuseCommand(hiddenId, viewer, "ad", null)));
        assertThat(pointService.getBalance(viewer).balance()).isEqualTo(900);
    }

    @Test
    @DisplayName("숨김을 풀면 열람 기록이 남아 있어 열람했던 회원에게 다시 열린 상태로 보인다")
    void 숨김_해제() {
        itemService.changeRecommendationVisibility(hiddenId, false);
        itemService.changeRecommendationVisibility(hiddenId, true);

        assertThat(itemService.getRecommendations(questionId, viewer))
                .filteredOn(item -> item.id().equals(hiddenId))
                .singleElement().satisfies(item -> assertThat(item.locked()).isFalse());
    }

    @Test
    @DisplayName("숨기면 그 아이템의 처리 대기 신고를 닫고, 숨김을 풀 때는 닫지 않는다")
    void 신고_닫기() {
        itemAccuseService.accuseRecommendation(new CreateItemAccuseCommand(hiddenId, viewer, "ad", null));

        itemService.changeRecommendationVisibility(hiddenId, true);
        assertThat(accuseService.getOpenAccuses(Item.TABLE_NAME, hiddenId)).hasSize(1);

        itemService.changeRecommendationVisibility(hiddenId, false);
        assertThat(accuseService.getOpenAccuses(Item.TABLE_NAME, hiddenId)).isEmpty();
    }

    @Test
    @DisplayName("숨긴 질문 글의 아이템도 숨길 수 있고, 없는 아이템이면 ITEM_RECOMMENDATION_NOT_FOUND")
    void 대상_찾기() {
        itemService.changeQuestionVisibility(questionId, false);
        itemService.changeRecommendationVisibility(hiddenId, false);
        itemService.changeQuestionVisibility(questionId, true);

        assertThat(seenBy(null)).containsExactly(visibleId);
        assertNotFound(() -> itemService.changeRecommendationVisibility(-1L, false));
    }
}
