package com.trendizm.backend.item.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.ErrorCode;
import com.trendizm.backend.item.application.dto.ItemQuestionAdminStatsResponse;
import com.trendizm.backend.item.application.dto.ItemQuestionAdminSummaryResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemCommentCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemAdminService;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.enums.ItemAdDisclosure;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 다른 테스트가 남긴 글과 섞이지 않게 목록은 제목에 KEY를 넣어 찾고, 현황은 만들기 전 값과의 차이로 본다 */
@SpringBootTest
@Transactional
class ItemAdminServiceTest {

    private static final String KEY = "관리자목록";

    @Autowired
    private ItemAdminService adminService;

    @Autowired
    private ItemService itemService;

    @Autowired
    private MemberService memberService;

    private ItemQuestionAdminStatsResponse before;
    private Long socks;
    private Long skincare;
    private Long hidden;

    /** 패션 글(추천 2개 중 1개 숨김, 댓글 2개 중 1개 삭제), 뷰티 글, 숨긴 패션 글 */
    @BeforeEach
    void setUp() {
        before = adminService.getStats();
        Long asker = memberService.register(new RegisterMemberCommand("asker@test.com", "encoded", "질문자", false));
        Long recommender = memberService.register(new RegisterMemberCommand("rec@test.com", "encoded", "추천자", false));
        socks = question(asker, ItemSubcategory.CLOTHING, KEY + " Socks 추천", "가".repeat(250));
        skincare = question(asker, ItemSubcategory.SKINCARE, KEY + " 스킨케어 추천", "짧은 본문");
        hidden = question(asker, ItemSubcategory.CLOTHING, KEY + " 숨긴 양말 글", "본문");
        itemService.changeQuestionVisibility(hidden, false);

        recommend(socks, recommender);
        Long hiddenItem = recommend(socks, recommender);
        itemService.changeRecommendationVisibility(hiddenItem, false);
        itemService.createComment(new CreateItemCommentCommand(socks, null, recommender, "댓글"));
        Long deleted = itemService.createComment(new CreateItemCommentCommand(socks, null, recommender, "지울 댓글")).id();
        itemService.deleteComment(deleted, recommender);
    }

    private Long question(Long userId, ItemSubcategory subcategory, String title, String content) {
        return itemService.createQuestion(new CreateItemQuestionCommand(userId, subcategory, title, content)).id();
    }

    private Long recommend(Long questionId, Long userId) {
        return itemService.createRecommendation(new CreateItemCommand(questionId, userId, "양말", null, null,
                List.of(), "설명", null, null, List.of(ItemAdDisclosure.NONE))).id();
    }

    private List<Long> ids(String status, String category, String keyword) {
        return adminService.getQuestions(status, category, keyword, 0, 20).content().stream()
                .map(ItemQuestionAdminSummaryResponse::id).toList();
    }

    private static void assertError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(code);
    }

    @Test
    @DisplayName("숨긴 글까지 최신순으로 주고, 상태·카테고리·제목(대소문자 무시)으로 거른다")
    void 목록_필터() {
        assertThat(ids("all", null, KEY)).containsExactly(hidden, skincare, socks);
        assertThat(ids("public", null, KEY)).containsExactly(skincare, socks);
        assertThat(ids("hidden", "", KEY)).containsExactly(hidden);
        assertThat(ids("all", "fashion", KEY)).containsExactly(hidden, socks);
        assertThat(ids(" PUBLIC ", " Fashion ", KEY + " socks")).containsExactly(socks);
        // %, _는 글자 그대로 찾는다
        assertThat(ids("all", null, KEY + "%")).isEmpty();
    }

    @Test
    @DisplayName("추천 수는 공개 추천만, 댓글 수는 지우지 않은 댓글만 센다. 본문은 앞 200자만 주고, 카테고리는 slug와 화면 이름을 준다")
    void 목록_내용() {
        ItemQuestionAdminSummaryResponse summary = adminService.getQuestions("all", "fashion", KEY + " socks", 0, 20)
                .content().get(0);

        assertThat(summary.recommendationCount()).isEqualTo(1);
        assertThat(summary.commentCount()).isEqualTo(1);
        assertThat(summary.contentPreview()).isEqualTo("가".repeat(200) + "…");
        assertThat(summary.category()).isEqualTo("fashion");
        assertThat(summary.categoryLabel()).isEqualTo("패션");
        assertThat(summary.subcategoryLabel()).isEqualTo(ItemSubcategory.CLOTHING.getLabel());
        assertThat(summary.status()).isEqualTo("public");
        assertThat(adminService.getQuestions("hidden", null, KEY, 0, 20).content().get(0).status())
                .isEqualTo("hidden");
    }

    @Test
    @DisplayName("id 목록 안의 글만 최신순으로 주고(숨긴 글 포함), 카테고리·제목으로 거른다. 없는 id는 빠지고 빈 목록이면 빈 페이지다")
    void 고른_글만() {
        List<Long> chosen = List.of(socks, hidden, -1L);

        assertThat(adminService.getQuestionsIn(chosen, null, null, 0, 20).content())
                .extracting(ItemQuestionAdminSummaryResponse::id).containsExactly(hidden, socks);
        assertThat(adminService.getQuestionsIn(chosen, "fashion", "socks", 0, 20).content())
                .extracting(ItemQuestionAdminSummaryResponse::id).containsExactly(socks);
        assertThat(adminService.getQuestionsIn(chosen, "beauty", null, 0, 20).content()).isEmpty();
        assertThat(adminService.getQuestionsIn(List.of(), null, null, 0, 20).totalElements()).isZero();
        assertError(() -> adminService.getQuestionsIn(chosen, "food", null, 0, 20), ItemErrorCode.ITEM_INVALID_CATEGORY);
    }

    @Test
    @DisplayName("상태 필터가 all·public·hidden이 아니면 ITEM_INVALID_STATUS_FILTER, 없는 카테고리면 ITEM_INVALID_CATEGORY")
    void 잘못된_필터() {
        assertError(() -> adminService.getQuestions("visible", null, null, 0, 20),
                ItemErrorCode.ITEM_INVALID_STATUS_FILTER);
        assertError(() -> adminService.getQuestions("all", "shoes", null, 0, 20), ItemErrorCode.ITEM_INVALID_CATEGORY);
    }

    @Test
    @DisplayName("현황은 전체·게시 중·숨김 질문 글 수다")
    void 현황() {
        ItemQuestionAdminStatsResponse after = adminService.getStats();

        assertThat(after.total() - before.total()).isEqualTo(3);
        assertThat(after.visible() - before.visible()).isEqualTo(2);
        assertThat(after.hidden() - before.hidden()).isEqualTo(1);
    }
}
