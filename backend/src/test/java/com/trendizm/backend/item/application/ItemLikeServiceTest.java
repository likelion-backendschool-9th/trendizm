package com.trendizm.backend.item.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.item.application.dto.ItemPreviewResponse;
import com.trendizm.backend.item.application.dto.ItemRecommendationsResponse;
import com.trendizm.backend.item.application.dto.ItemsResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.dto.command.ItemQuestionQuery;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemService;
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

/** 추천 아이템 "추천해요"와, 추천 수에 따른 상세 정렬·목록 미리보기 */
@SpringBootTest
@Transactional
class ItemLikeServiceTest {

    @Autowired
    private ItemService itemService;

    @Autowired
    private MemberService memberService;

    @Autowired
    private PointService pointService;

    private Long asker;
    private Long recommender;
    private Long alice;
    private Long bob;
    private Long questionId;

    @BeforeEach
    void setUp() {
        asker = memberService.register(new RegisterMemberCommand("asker@test.com", "encoded", "질문자", false));
        recommender = memberService.register(new RegisterMemberCommand("rec@test.com", "encoded", "추천자", false));
        alice = memberService.register(new RegisterMemberCommand("alice@test.com", "encoded", "앨리스", false));
        bob = memberService.register(new RegisterMemberCommand("bob@test.com", "encoded", "밥", false));
        questionId = itemService.createQuestion(
                new CreateItemQuestionCommand(asker, ItemSubcategory.CLOTHING, "양말 추천해주세요", "따뜻한 양말")).id();
        // 열람(100P)에 쓸 포인트를 넣어 둔다 (충전 기능 전이라 후기 보상으로 채운다)
        pointService.rewardForReview(alice, 1L, 1000);
        pointService.rewardForReview(bob, 2L, 1000);
    }

    private Long recommend(String title) {
        return itemService.createRecommendation(new CreateItemCommand(questionId, recommender, title, null, null,
                List.of(), "설명", null, null, List.of(ItemAdDisclosure.NONE))).id();
    }

    private Long unlockedBy(Long itemId, Long... users) {
        for (Long user : users) {
            itemService.unlockRecommendation(itemId, user);
        }
        return itemId;
    }

    private ItemRecommendationsResponse seenBy(Long itemId, Long viewerId) {
        return itemService.getRecommendations(questionId, viewerId).stream()
                .filter(item -> item.id().equals(itemId)).findFirst().orElseThrow();
    }

    private ErrorAssert assertError(Runnable call) {
        return code -> assertThatThrownBy(call::run).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(code);
    }

    private interface ErrorAssert {
        void is(ItemErrorCode code);
    }

    @Test
    @DisplayName("열어 본 아이템에 추천하면 추천 수가 오르고, 두 번 눌러도 한 번만 센다. 취소하면 내려간다")
    void 추천과_취소() {
        Long itemId = unlockedBy(recommend("포근 양말"), alice);

        itemService.likeRecommendation(itemId, alice);
        itemService.likeRecommendation(itemId, alice);

        assertThat(seenBy(itemId, alice).likeCount()).isEqualTo(1);
        assertThat(seenBy(itemId, alice).likedByMe()).isTrue();
        assertThat(seenBy(itemId, bob).likedByMe()).as("다른 회원 기준으로는 누르지 않은 상태").isFalse();
        assertThat(seenBy(itemId, null).likeCount()).as("잠겨 있어도 추천 수는 보인다").isEqualTo(1);

        itemService.unlikeRecommendation(itemId, alice);
        itemService.unlikeRecommendation(itemId, alice);
        assertThat(seenBy(itemId, alice).likeCount()).isZero();
        assertThat(seenBy(itemId, alice).likedByMe()).isFalse();
    }

    @Test
    @DisplayName("잠금 해제하지 않은 아이템은 ITEM_LIKE_NOT_UNLOCKED, 내 아이템은 ITEM_LIKE_OWN_ITEM, 없는 아이템은 ITEM_RECOMMENDATION_NOT_FOUND")
    void 추천할_수_없는_경우() {
        Long itemId = recommend("포근 양말");

        assertError(() -> itemService.likeRecommendation(itemId, alice)).is(ItemErrorCode.ITEM_LIKE_NOT_UNLOCKED);
        assertError(() -> itemService.likeRecommendation(itemId, recommender)).is(ItemErrorCode.ITEM_LIKE_OWN_ITEM);
        assertError(() -> itemService.likeRecommendation(999_999L, alice))
                .is(ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND);
        assertThat(seenBy(itemId, null).likeCount()).isZero();
    }

    @Test
    @DisplayName("숨긴 질문 글의 아이템은 추천할 수 없다(ITEM_RECOMMENDATION_NOT_FOUND)")
    void 숨긴_글() {
        Long itemId = unlockedBy(recommend("포근 양말"), alice);
        itemService.changeQuestionVisibility(questionId, false);

        assertError(() -> itemService.likeRecommendation(itemId, alice))
                .is(ItemErrorCode.ITEM_RECOMMENDATION_NOT_FOUND);
    }

    @Test
    @DisplayName("상세의 추천 아이템은 추천 많은 순이고, 같으면 먼저 등록한 순이다")
    void 상세_정렬() {
        Long first = recommend("첫째");
        Long second = unlockedBy(recommend("둘째"), alice, bob);
        Long third = unlockedBy(recommend("셋째"), alice);
        itemService.likeRecommendation(second, alice);
        itemService.likeRecommendation(second, bob);
        itemService.likeRecommendation(third, alice);

        assertThat(itemService.getRecommendations(questionId, null)).extracting(ItemRecommendationsResponse::id)
                .containsExactly(second, third, first);
    }

    @Test
    @DisplayName("목록에는 질문마다 추천 많은 순 최대 5개를 잠긴 미리보기(아이템 정보 없이 연령대·성별·추천 수)로 담는다")
    void 목록_미리보기() {
        List<Long> items = new java.util.ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            items.add(recommend("아이템" + i));
        }
        Long popular = unlockedBy(items.get(5), alice, bob);
        itemService.likeRecommendation(popular, alice);
        itemService.likeRecommendation(popular, bob);

        ItemsResponse summary = itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 10))
                .content().stream().filter(q -> q.id().equals(questionId)).findFirst().orElseThrow();

        assertThat(summary.recommendationCount()).isEqualTo(6);
        assertThat(summary.topRecommendations()).hasSize(5);
        assertThat(summary.topRecommendations()).extracting(ItemPreviewResponse::id)
                .containsExactly(popular, items.get(0), items.get(1), items.get(2), items.get(3));
        assertThat(summary.topRecommendations().get(0).likeCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("목록 미리보기는 질문마다 따로 고르고, 추천이 없는 질문은 비어 있다")
    void 질문별_미리보기() {
        Long first = recommend("첫 질문 아이템");
        Long otherQuestion = itemService.createQuestion(
                new CreateItemQuestionCommand(asker, ItemSubcategory.CLOTHING, "모자 추천해주세요", "따뜻한 모자")).id();
        Long otherItem = itemService.createRecommendation(new CreateItemCommand(otherQuestion, recommender, "털모자",
                null, null, List.of(), "설명", null, null, List.of(ItemAdDisclosure.NONE))).id();
        Long emptyQuestion = itemService.createQuestion(
                new CreateItemQuestionCommand(asker, ItemSubcategory.CLOTHING, "장갑 추천해주세요", "따뜻한 장갑")).id();

        java.util.Map<Long, List<Long>> previews = itemService.getQuestions(new ItemQuestionQuery(null, null, 0, 10))
                .content().stream().collect(java.util.stream.Collectors.toMap(ItemsResponse::id,
                        q -> q.topRecommendations().stream().map(ItemPreviewResponse::id).toList()));

        assertThat(previews.get(questionId)).containsExactly(first);
        assertThat(previews.get(otherQuestion)).containsExactly(otherItem);
        assertThat(previews.get(emptyQuestion)).isEmpty();
    }
}
