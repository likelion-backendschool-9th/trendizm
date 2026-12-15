package com.trendizm.backend.admin.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.admin.application.dto.AdminItemsQuestionsResponse;
import com.trendizm.backend.admin.application.dto.AdminItemsStatsResponse;
import com.trendizm.backend.admin.application.port.AdminItemService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.exception.ItemErrorCode;
import com.trendizm.backend.item.application.port.ItemService;
import com.trendizm.backend.item.domain.enums.ItemSubcategory;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 다른 테스트가 남긴 글과 섞이지 않게 목록은 제목에 KEY를 넣어 찾고, 현황은 만들기 전 값과의 차이로 본다 */
@SpringBootTest
@Transactional
class AdminItemServiceTest {

    private static final String KEY = "관리자아이템";
    private static final String QUESTIONS = "item_questions";

    @Autowired
    private AdminItemService adminItemService;

    @Autowired
    private ItemService itemService;

    @Autowired
    private AccuseService accuseService;

    @Autowired
    private MemberService memberService;

    private AdminItemsStatsResponse before;
    private Long accused;
    private Long handled;
    private Long quiet;
    private Long reporter1;
    private Long reporter2;

    /** 신고 2개가 대기 중인 글(작성자 탈퇴), 신고를 숨김으로 처리한 글, 신고 없는 글 */
    @BeforeEach
    void setUp() {
        before = adminItemService.getStats();
        Long asker = member("asker", "질문자");
        Long leaver = member("leaver", "떠난회원");
        reporter1 = member("r1", "신고자1");
        reporter2 = member("r2", "신고자2");
        accused = question(leaver, "신고 대기 글");
        handled = question(asker, "처리한 글");
        quiet = question(asker, "조용한 글");

        accuse(accused, reporter1);
        accuse(accused, reporter2);
        accuse(handled, reporter1);
        // 숨기면 그 글의 대기 신고가 닫힌다
        itemService.changeQuestionVisibility(handled, false);
        memberService.withdraw(leaver, "encoded", Instant.now());
    }

    private Long member(String id, String nickname) {
        return memberService.register(new RegisterMemberCommand(id + "@test.com", "encoded", nickname, false));
    }

    private Long question(Long userId, String title) {
        return itemService.createQuestion(
                new CreateItemQuestionCommand(userId, ItemSubcategory.CLOTHING, KEY + " " + title, "본문")).id();
    }

    private void accuse(Long questionId, Long userId) {
        accuseService.accuseLookupMeme(new CreateAccuseCommand(QUESTIONS, questionId, null, userId, "hate", null));
    }

    @Test
    @DisplayName("목록에 작성자 닉네임(탈퇴하면 '탈퇴한 회원')과 처리 대기 신고 수를 붙인다. 처리된 신고는 세지 않는다")
    void 목록() {
        List<AdminItemsQuestionsResponse> questions = adminItemService.getQuestions("all", null, KEY, 0, 20).content();
        Map<Long, AdminItemsQuestionsResponse> byId = questions.stream()
                .collect(Collectors.toMap(AdminItemsQuestionsResponse::id, question -> question));

        assertThat(byId).containsOnlyKeys(accused, handled, quiet);
        assertThat(byId.get(accused).openAccuseCount()).isEqualTo(2);
        assertThat(byId.get(accused).authorNickname()).isEqualTo("탈퇴한 회원");
        assertThat(byId.get(handled).openAccuseCount()).isZero();
        assertThat(byId.get(handled).status()).isEqualTo("hidden");
        assertThat(byId.get(quiet).openAccuseCount()).isZero();
        assertThat(byId.get(quiet).authorNickname()).isEqualTo("질문자");
    }

    @Test
    @DisplayName("검색어 앞뒤의 줄바꿈 없는 공백(NBSP)·폭 없는 공백·BOM·한글 채움 문자·점자 빈칸은 지우고 찾는다(복사해 붙인 제목). 신고 접수 필터도 같다")
    void 검색어_앞뒤_보이지_않는_글자() {
        String pasted = "\u00A0\uFEFF" + KEY + " 조용한\u200B\u3000";

        assertThat(adminItemService.getQuestions("all", null, pasted, 0, 20).content())
                .extracting(AdminItemsQuestionsResponse::id).containsExactly(quiet);
        // 한글 채움 문자(ㅤ)·점자 빈칸도 보이지 않는 글자로 보고 지운다
        String filler = "\u3164" + KEY + " 조용한\u2800";
        assertThat(adminItemService.getQuestions("all", null, filler, 0, 20).content())
                .extracting(AdminItemsQuestionsResponse::id).containsExactly(quiet);
        assertThat(adminItemService.getQuestions("accused", null, "\u00A0" + KEY + "\u00A0", 0, 20).content())
                .extracting(AdminItemsQuestionsResponse::id).containsExactly(accused);
    }

    @Test
    @DisplayName("현황의 accused는 처리 대기 신고가 있는 질문 글 수다(신고 수가 아니라 글 수)")
    void 현황() {
        AdminItemsStatsResponse after = adminItemService.getStats();

        assertThat(after.total() - before.total()).isEqualTo(3);
        assertThat(after.visible() - before.visible()).isEqualTo(2);
        assertThat(after.hidden() - before.hidden()).isEqualTo(1);
        assertThat(after.accused() - before.accused()).isEqualTo(1);
    }

    @Test
    @DisplayName("accused는 처리 대기 신고가 있는 글만 준다(대소문자 무시). 신고 수와 개수는 현황의 accused와 맞는다")
    void 신고_접수_필터() {
        List<AdminItemsQuestionsResponse> questions = adminItemService.getQuestions(" Accused ", null, KEY, 0, 20).content();

        assertThat(questions).extracting(AdminItemsQuestionsResponse::id).containsExactly(accused);
        assertThat(questions.getFirst().openAccuseCount()).isEqualTo(2);
        assertThat(questions.getFirst().authorNickname()).isEqualTo("탈퇴한 회원");
        assertThat(adminItemService.getQuestions("accused", "beauty", KEY, 0, 20).content()).isEmpty();
    }

    @Test
    @DisplayName("잘못된 상태 필터는 ITEM_INVALID_STATUS_FILTER이고, 메시지에 관리자 API가 받는 값(accused 포함)이 모두 나온다")
    void 잘못된_상태_필터() {
        assertThatThrownBy(() -> adminItemService.getQuestions("deleted", null, KEY, 0, 20))
                .isInstanceOf(BusinessException.class)
                .hasMessageContainingAll("all", "public", "hidden", "accused")
                .extracting("errorCode").isEqualTo(ItemErrorCode.ITEM_INVALID_STATUS_FILTER);
    }

    @Test
    @DisplayName("목록이 비어도 신고·회원을 조회하지 않고 빈 페이지를 준다")
    void 빈_목록() {
        assertThat(adminItemService.getQuestions("all", null, KEY + " 없는 제목", 0, 20).content()).isEmpty();
    }
}
