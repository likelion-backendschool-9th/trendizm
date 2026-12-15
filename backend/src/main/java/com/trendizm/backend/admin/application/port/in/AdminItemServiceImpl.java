package com.trendizm.backend.admin.application.port.in;

import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.admin.application.dto.AdminItemsQuestionsResponse;
import com.trendizm.backend.admin.application.dto.AdminItemsStatsResponse;
import com.trendizm.backend.admin.application.port.AdminItemService;
import com.trendizm.backend.admin.application.port.in.lib.AdminSearchKeyword;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.admin.domain.enums.AccuseTargetType;
import com.trendizm.backend.item.application.dto.ItemQuestionAdminStatsResponse;
import com.trendizm.backend.item.application.dto.ItemQuestionAdminSummaryResponse;
import com.trendizm.backend.item.application.port.ItemAdminService;
import com.trendizm.backend.member.application.dto.MemberResponse;
import com.trendizm.backend.member.application.port.MemberService;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminItemServiceImpl implements AdminItemService {

    static final String UNKNOWN_MEMBER = "탈퇴한 회원";
    /** 신고(accuses.target)에 저장된 질문 글 테이블 이름 */
    private static final String QUESTION = AccuseTargetType.ITEM_QUESTION.tableName();
    /** 처리 대기 신고가 있는 글만 보는 상태 필터 */
    private static final String ACCUSED = "accused";

    private final ItemAdminService itemAdminService;
    private final AccuseService accuseService;
    private final MemberService memberService;

    /**
     * 질문 글을 한 페이지 가져온 뒤 그 글들의 작성자와 처리 대기 신고 수를 한 번에 붙인다.
     * status가 accused면 처리 대기 신고가 걸린 글 id(관리자가 처리하므로 적다)를 먼저 받아 그 글만 가져온다
     */
    @Override
    public PageResponse<AdminItemsQuestionsResponse> getQuestions(String status, String category, String keyword,
                                                                  int page, int size) {
        PageResponse<ItemQuestionAdminSummaryResponse> questions;
        Map<Long, Long> accuses;
        keyword = AdminSearchKeyword.strip(keyword);
        if (ACCUSED.equalsIgnoreCase(status == null ? null : status.strip())) {
            accuses = accuseService.countAllOpenAccuses(QUESTION);
            questions = itemAdminService.getQuestionsIn(accuses.keySet(), category, keyword, page, size);
        } else {
            questions = itemAdminService.getQuestions(status, category, keyword, page, size);
            List<Long> ids = questions.content().stream().map(ItemQuestionAdminSummaryResponse::id).toList();
            accuses = accuseService.countOpenAccuses(QUESTION, ids);
        }
        Set<Long> authorIds = questions.content().stream().map(ItemQuestionAdminSummaryResponse::userId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, MemberResponse> members = authorIds.isEmpty() ? Map.of() : memberService.getMembers(authorIds);
        List<AdminItemsQuestionsResponse> content = questions.content().stream()
                .map(question -> AdminItemsQuestionsResponse.of(question, nickname(members, question.userId()),
                        accuses.getOrDefault(question.id(), 0L)))
                .toList();
        return new PageResponse<>(content, questions.page(), questions.size(), questions.totalElements(),
                questions.totalPages(), questions.hasNext());
    }

    @Override
    public AdminItemsStatsResponse getStats() {
        ItemQuestionAdminStatsResponse questions = itemAdminService.getStats();
        return new AdminItemsStatsResponse(questions.total(), questions.visible(), questions.hidden(),
                accuseService.countOpenTargets(QUESTION));
    }

    private static String nickname(Map<Long, MemberResponse> members, Long memberId) {
        MemberResponse member = memberId == null ? null : members.get(memberId);
        return member == null || member.withdrawn() ? UNKNOWN_MEMBER : member.nickname();
    }
}
