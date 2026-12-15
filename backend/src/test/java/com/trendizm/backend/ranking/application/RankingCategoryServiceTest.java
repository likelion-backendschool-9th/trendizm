package com.trendizm.backend.ranking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.ranking.application.dto.RankingCategoryResponse;
import com.trendizm.backend.ranking.application.dto.command.RankingCategoryDraft;
import com.trendizm.backend.ranking.application.exception.RankingErrorCode;
import com.trendizm.backend.ranking.application.port.RankingService;
import com.trendizm.backend.ranking.application.port.out.RankingRepository;
import com.trendizm.backend.ranking.application.port.out.RankingTabRepository;
import com.trendizm.backend.ranking.domain.entity.TrendRanking;
import com.trendizm.backend.ranking.domain.entity.TrendRankingCategory;
import com.trendizm.backend.ranking.domain.enums.Platform;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 카테고리 편집의 '적용'(saveCategories). 조회(탭·스냅샷)는 RankingServiceTest가 본다 */
@SpringBootTest
@Transactional
class RankingCategoryServiceTest {

    private static final LocalDateTime COLLECTED_AT = LocalDateTime.of(2026, 11, 24, 9, 0);

    @Autowired
    private RankingService rankingService;

    @Autowired
    private RankingRepository rankingRepository;

    @Autowired
    private RankingTabRepository tabRepository;

    private Long sportsId;
    private Long foodId;
    private Long uncategorizedId;
    private Long xFoodId;

    /**
     * youtube: sports(순위 있음), food(순위 없음), uncategorized(미분류). x: food(순위 없음).
     * 테스트가 끝나면 롤백된다
     */
    @BeforeEach
    void setUp() {
        sportsId = tabRepository.save(TrendRankingCategory.create(Platform.youtube, "sports", "운동/스포츠")).getId();
        foodId = tabRepository.save(TrendRankingCategory.create(Platform.youtube, "food", "맛집/음식")).getId();
        uncategorizedId = tabRepository.save(TrendRankingCategory.create(Platform.youtube, "uncategorized", "미분류")).getId();
        xFoodId = tabRepository.save(TrendRankingCategory.create(Platform.x, "food", "맛집/음식")).getId();
        rankingRepository.save(TrendRanking.create(sportsId, Platform.youtube, 1, "러닝", null, COLLECTED_AT));
    }

    @Test
    @DisplayName("적용: 고치기·만들기를 한 번에 하고 목록 순서대로 1부터 번호를 매긴다. 미분류는 맨 뒤, 이름의 앞뒤 공백은 지운다")
    void 적용() {
        List<RankingCategoryResponse> categories = rankingService.saveCategories("youtube", List.of(
                new RankingCategoryDraft(foodId, "eat", "먹방"),
                new RankingCategoryDraft(null, "travel", "  여행 "),
                new RankingCategoryDraft(sportsId, "sports", "운동/스포츠")), false).categories();

        assertThat(categories).extracting(RankingCategoryResponse::slug, RankingCategoryResponse::title)
                .containsExactly(tuple("eat", "먹방"), tuple("travel", "여행"), tuple("sports", "운동/스포츠"),
                        tuple("uncategorized", "미분류"));
        assertThat(categories).extracting(category -> tabRepository.findById(category.id()).orElseThrow().getSortOrder())
                .containsExactly(1, 2, 3, null);
        // 순위는 카테고리를 id로 가리켜서, slug를 바꿔도 새 slug로 찾는다
        assertThat(rankingService.getLatestSnapshot("youtube", "sports").rankings()).hasSize(1);
        assertErrorCode(() -> rankingService.getLatestSnapshot("youtube", "food"),
                RankingErrorCode.RANKING_CATEGORY_NOT_FOUND);
    }

    @Test
    @DisplayName("적용: 목록에 없는 기존 카테고리는 지운다. 다른 플랫폼의 카테고리는 그대로다")
    void 삭제() {
        rankingService.saveCategories("youtube", List.of(new RankingCategoryDraft(sportsId, "sports", "운동/스포츠")), false);

        assertThat(tabRepository.findById(foodId)).isEmpty();
        assertThat(tabRepository.findById(uncategorizedId)).isPresent();
        assertThat(tabRepository.findById(xFoodId)).isPresent();
    }

    @Test
    @DisplayName("적용: 지울 카테고리에 저장된 순위가 있으면 RANKING_CATEGORY_IN_USE이고, 같이 보낸 다른 변경도 하지 않는다")
    void 삭제_막힘() {
        assertErrorCode(() -> rankingService.saveCategories("youtube", List.of(
                        new RankingCategoryDraft(foodId, "eat", "먹방"),
                        new RankingCategoryDraft(null, "travel", "여행")), false),
                RankingErrorCode.RANKING_CATEGORY_IN_USE);

        assertThat(tabRepository.findById(sportsId)).isPresent();
        assertThat(tabRepository.findById(foodId).orElseThrow().getSlug()).isEqualTo("food");
        assertThat(tabRepository.findByPlatformAndSlug(Platform.youtube, "travel")).isEmpty();
    }

    @Test
    @DisplayName("적용: 두 카테고리의 slug·이름을 서로 맞바꿀 수 있다 (UNIQUE에 걸리지 않는다)")
    void 맞바꾸기() {
        rankingService.saveCategories("youtube", List.of(
                new RankingCategoryDraft(sportsId, "food", "맛집/음식"),
                new RankingCategoryDraft(foodId, "sports", "운동/스포츠")), false);

        TrendRankingCategory sports = tabRepository.findById(sportsId).orElseThrow();
        TrendRankingCategory food = tabRepository.findById(foodId).orElseThrow();
        assertThat(sports.getSlug()).isEqualTo("food");
        assertThat(sports.getTitle()).isEqualTo("맛집/음식");
        assertThat(food.getSlug()).isEqualTo("sports");
        assertThat(food.getTitle()).isEqualTo("운동/스포츠");
    }

    @Test
    @DisplayName("적용: 지운 카테고리의 slug·이름을 새 카테고리가 바로 쓸 수 있다")
    void 지운_값_다시_쓰기() {
        List<RankingCategoryResponse> categories = rankingService.saveCategories("youtube", List.of(
                new RankingCategoryDraft(sportsId, "sports", "운동/스포츠"),
                new RankingCategoryDraft(null, "food", "맛집/음식")), false).categories();

        assertThat(tabRepository.findById(foodId)).isEmpty();
        assertThat(categories.get(1).slug()).isEqualTo("food");
        assertThat(categories.get(1).id()).isNotEqualTo(foodId);
    }

    @Test
    @DisplayName("적용: 목록 안에서 slug·이름이 겹치거나 미분류의 이름과 겹치면 409. 다른 플랫폼과는 겹쳐도 된다")
    void 중복() {
        assertErrorCode(() -> rankingService.saveCategories("youtube", List.of(
                        new RankingCategoryDraft(sportsId, "sports", "운동/스포츠"),
                        new RankingCategoryDraft(foodId, "sports", "맛집/음식")), false),
                RankingErrorCode.RANKING_CATEGORY_SLUG_DUPLICATE);
        assertErrorCode(() -> rankingService.saveCategories("youtube", List.of(
                        new RankingCategoryDraft(sportsId, "sports", "운동/스포츠"),
                        new RankingCategoryDraft(foodId, "food", " 운동/스포츠")), false),
                RankingErrorCode.RANKING_CATEGORY_TITLE_DUPLICATE);
        assertErrorCode(() -> rankingService.saveCategories("youtube", List.of(
                        new RankingCategoryDraft(sportsId, "sports", "운동/스포츠"),
                        new RankingCategoryDraft(foodId, "food", "미분류")), false),
                RankingErrorCode.RANKING_CATEGORY_TITLE_DUPLICATE);

        assertThat(rankingService.saveCategories("x", List.of(
                new RankingCategoryDraft(xFoodId, "food", "맛집/음식"),
                new RankingCategoryDraft(null, "sports", "운동/스포츠")), false).categories()).hasSize(2);
    }

    @Test
    @DisplayName("적용: 미분류 id나 slug uncategorized를 넣으면 RANKING_CATEGORY_LOCKED")
    void 미분류_잠금() {
        assertErrorCode(() -> rankingService.saveCategories("youtube", List.of(
                        new RankingCategoryDraft(sportsId, "sports", "운동/스포츠"),
                        new RankingCategoryDraft(uncategorizedId, "uncategorized", "기타")), false),
                RankingErrorCode.RANKING_CATEGORY_LOCKED);
        assertErrorCode(() -> rankingService.saveCategories("youtube", List.of(
                        new RankingCategoryDraft(sportsId, "uncategorized", "운동/스포츠")), false),
                RankingErrorCode.RANKING_CATEGORY_LOCKED);
    }

    @Test
    @DisplayName("적용: 없는 id·다른 플랫폼의 id면 RANKING_CATEGORY_NOT_FOUND, 같은 id가 두 번이면 RANKING_CATEGORY_LIST_INVALID")
    void 잘못된_id() {
        assertErrorCode(() -> rankingService.saveCategories("youtube", List.of(
                        new RankingCategoryDraft(-1L, "sports", "운동/스포츠")), false),
                RankingErrorCode.RANKING_CATEGORY_NOT_FOUND);
        assertErrorCode(() -> rankingService.saveCategories("youtube", List.of(
                        new RankingCategoryDraft(sportsId, "sports", "운동/스포츠"),
                        new RankingCategoryDraft(xFoodId, "food", "맛집/음식")), false),
                RankingErrorCode.RANKING_CATEGORY_NOT_FOUND);
        assertErrorCode(() -> rankingService.saveCategories("youtube", List.of(
                        new RankingCategoryDraft(sportsId, "sports", "운동/스포츠"),
                        new RankingCategoryDraft(sportsId, "sports2", "운동2")), false),
                RankingErrorCode.RANKING_CATEGORY_LIST_INVALID);
        assertErrorCode(() -> rankingService.saveCategories("naver", List.of(), false),
                RankingErrorCode.RANKING_PLATFORM_NOT_FOUND);
    }

    @Test
    @DisplayName("적용: 카테고리 개수에는 한도가 없다. 미분류를 빼고 15개도 된다")
    void 개수_한도_없음() {
        assertThat(rankingService.saveCategories("youtube", drafts(15), false).categories()).hasSize(16);
    }

    @Test
    @DisplayName("적용: 미분류 만들기(createUncategorized)가 false면 미분류가 없는 플랫폼에도 미분류를 만들지 않는다")
    void 적용_미분류_안_만듦() {
        List<RankingCategoryResponse> categories = rankingService.saveCategories("x", List.of(
                new RankingCategoryDraft(xFoodId, "food", "맛집/음식"),
                new RankingCategoryDraft(null, "travel", "여행")), false).categories();

        assertThat(categories).extracting(RankingCategoryResponse::slug).containsExactly("food", "travel");
        assertThat(tabRepository.findByPlatformAndSlug(Platform.x, "uncategorized")).isEmpty();
    }

    @Test
    @DisplayName("미분류 만들기: 미분류가 없는 플랫폼에 이름 '미분류'로 만들고, 순서 번호 없이 맨 뒤에 둔다")
    void 미분류_만들기() {
        List<RankingCategoryResponse> categories = rankingService.saveCategories("x", List.of(
                new RankingCategoryDraft(xFoodId, "food", "맛집/음식")), true).categories();

        assertThat(categories).extracting(RankingCategoryResponse::slug, RankingCategoryResponse::title)
                .containsExactly(tuple("food", "맛집/음식"), tuple("uncategorized", "미분류"));
        assertThat(tabRepository.findByPlatformAndSlug(Platform.x, "uncategorized").orElseThrow().getSortOrder()).isNull();
        // 공개 탭에는 여전히 나오지 않는다
        assertThat(rankingService.getTabs("x").categories()).extracting(RankingCategoryResponse::slug)
                .containsExactly("food");
    }

    @Test
    @DisplayName("미분류 만들기: 이미 있으면 그대로 두고, 미분류는 10개 한도에 세지 않는다")
    void 미분류_만들기_이미_있음() {
        List<RankingCategoryResponse> categories = rankingService.saveCategories("youtube", drafts(10), true).categories();

        assertThat(categories).hasSize(11);
        assertThat(categories.getLast().id()).isEqualTo(uncategorizedId);
    }

    @Test
    @DisplayName("미분류 만들기: 다른 카테고리가 이름 '미분류'를 쓰면 RANKING_CATEGORY_TITLE_DUPLICATE이고 아무것도 바꾸지 않는다")
    void 미분류_만들기_이름_겹침() {
        assertErrorCode(() -> rankingService.saveCategories("x", List.of(
                        new RankingCategoryDraft(xFoodId, "food", "미분류")), true),
                RankingErrorCode.RANKING_CATEGORY_TITLE_DUPLICATE);
        assertThat(tabRepository.findByPlatformAndSlug(Platform.x, "uncategorized")).isEmpty();
    }

    /** sports(순위 있음)를 남기고 나머지는 새 카테고리로 채운 count개 */
    private List<RankingCategoryDraft> drafts(int count) {
        return IntStream.range(0, count)
                .mapToObj(index -> index == 0
                        ? new RankingCategoryDraft(sportsId, "sports", "운동/스포츠")
                        : new RankingCategoryDraft(null, "new-" + index, "새 카테고리 " + index))
                .toList();
    }

    private static void assertErrorCode(ThrowingCallable call, ErrorCode errorCode) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class, e ->
                assertThat(e.getErrorCode()).isEqualTo(errorCode));
    }
}
