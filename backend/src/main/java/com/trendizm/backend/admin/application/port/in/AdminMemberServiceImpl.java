package com.trendizm.backend.admin.application.port.in;

import com.trendizm.backend.accuse.application.dto.ReceivedAccuseResponse;
import com.trendizm.backend.accuse.application.dto.ReceivedAccuseStatsResponse;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.admin.application.dto.AdminMemberAccusesResponse;
import com.trendizm.backend.admin.application.dto.AdminMemberActivitiesCountsResponse;
import com.trendizm.backend.admin.application.dto.AdminMemberActivitiesResponse;
import com.trendizm.backend.admin.application.dto.AdminMembersResponse;
import com.trendizm.backend.admin.application.dto.AdminReceivedAccuseResponse;
import com.trendizm.backend.admin.application.exception.AdminErrorCode;
import com.trendizm.backend.admin.application.port.AdminMemberService;
import com.trendizm.backend.admin.domain.enums.MemberActivityKind;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.item.application.dto.ItemActivityCountsResponse;
import com.trendizm.backend.item.application.dto.ItemMemberActivityResponse;
import com.trendizm.backend.item.application.port.ItemModerationService;
import com.trendizm.backend.lookup.application.dto.MemeActivityCountsResponse;
import com.trendizm.backend.lookup.application.dto.MemeMemberActivityResponse;
import com.trendizm.backend.lookup.application.port.MemeAdminService;
import com.trendizm.backend.member.application.dto.AdminMemberSanctionsResponse;
import com.trendizm.backend.member.application.dto.AdminMembersStatsResponse;
import com.trendizm.backend.member.application.dto.MemberAdminSummaryResponse;
import com.trendizm.backend.member.application.dto.command.SanctionMemberCommand;
import com.trendizm.backend.member.application.port.MemberAdminService;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.rating.application.dto.RatingMemberActivityResponse;
import com.trendizm.backend.rating.application.port.RatingModerationService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminMemberServiceImpl implements AdminMemberService {

    private final MemberAdminService memberAdminService;
    private final MemeAdminService memeAdminService;
    private final ItemModerationService itemModerationService;
    private final RatingModerationService ratingModerationService;
    private final AccuseService accuseService;
    private final MemberService memberService;

    /** 회원을 한 페이지 가져온 뒤 그 회원들의 활동 수를 종류마다 한 번에 센다(활동 쿼리 6번) */
    @Override
    public PageResponse<AdminMembersResponse> getMembers(String status, String keyword, int page, int size) {
        PageResponse<MemberAdminSummaryResponse> members = memberAdminService.getMembers(status, keyword, page, size);
        List<Long> ids = members.content().stream().map(MemberAdminSummaryResponse::id).toList();
        Map<Long, MemeActivityCountsResponse> memes = memeAdminService.getActivityCounts(ids);
        Map<Long, ItemActivityCountsResponse> items = itemModerationService.getActivityCounts(ids);
        Map<Long, Long> reviews = ratingModerationService.getReviewCounts(ids);
        List<AdminMembersResponse> content = members.content().stream()
                .map(member -> toSummary(member, memes.get(member.id()), items.get(member.id()),
                        reviews.getOrDefault(member.id(), 0L)))
                .toList();
        return new PageResponse<>(content, members.page(), members.size(), members.totalElements(),
                members.totalPages(), members.hasNext());
    }

    @Override
    public AdminMembersStatsResponse getStats() {
        return memberAdminService.getStats();
    }

    @Override
    public AdminMemberSanctionsResponse getSanctions(Long memberId) {
        return memberAdminService.getSanctions(memberId);
    }

    /**
     * 회원이 있는지 먼저 본다(없는 id로 빈 목록을 주지 않게). 요약과 목록은 accuse가 회원 기준 인덱스로 센다.
     * 전체 수는 목록의 totalElements를 써서 요약과 목록의 숫자가 어긋나지 않게 한다
     */
    @Override
    public AdminMemberAccusesResponse getReceivedAccuses(Long memberId, int page, int size) {
        memberService.getMember(memberId);
        ReceivedAccuseStatsResponse stats = accuseService.getReceivedAccuseStats(memberId);
        PageResponse<ReceivedAccuseResponse> accuses = accuseService.getReceivedAccuses(memberId, page, size);
        List<AdminReceivedAccuseResponse> content = accuses.content().stream().map(AdminReceivedAccuseResponse::of).toList();
        return new AdminMemberAccusesResponse(accuses.totalElements(), stats.open(), stats.actioned(), stats.adMarked(),
                new PageResponse<>(content, accuses.page(), accuses.size(), accuses.totalElements(),
                        accuses.totalPages(), accuses.hasNext()));
    }

    /** 회원 목록과 같은 집계를 회원 한 명으로 부른다 */
    @Override
    public AdminMemberActivitiesCountsResponse getActivityCounts(Long memberId) {
        memberService.getMember(memberId);
        MemeActivityCountsResponse meme = memeAdminService.getActivityCounts(List.of(memberId)).get(memberId);
        ItemActivityCountsResponse item = itemModerationService.getActivityCounts(List.of(memberId)).get(memberId);
        long reviews = ratingModerationService.getReviewCounts(List.of(memberId)).getOrDefault(memberId, 0L);
        return new AdminMemberActivitiesCountsResponse(meme.interpretations(), meme.comments(), item.questions(),
                item.recommendations(), item.comments(), reviews);
    }

    @Override
    public PageResponse<AdminMemberActivitiesResponse> getActivities(Long memberId, String kind, int page, int size) {
        memberService.getMember(memberId);
        MemberActivityKind activity = MemberActivityKind.fromSlug(kind)
                .orElseThrow(() -> new BusinessException(AdminErrorCode.ADMIN_INVALID_ACTIVITY_KIND));
        return switch (activity) {
            case MEME_OPINION -> mapMeme(activity, memeAdminService.getMemberOpinions(memberId, page, size));
            case MEME_COMMENT -> mapMeme(activity, memeAdminService.getMemberComments(memberId, page, size));
            case ITEM_QUESTION -> mapItem(activity, itemModerationService.getMemberQuestions(memberId, page, size));
            case ITEM_RECOMMENDATION -> mapItem(activity, itemModerationService.getMemberRecommendations(memberId, page, size));
            case ITEM_COMMENT -> mapItem(activity, itemModerationService.getMemberComments(memberId, page, size));
            case RATING_REVIEW -> mapRating(activity, ratingModerationService.getMemberReviews(memberId, page, size));
        };
    }

    /** 도메인 줄을 관리자 응답으로 옮긴다. 종류만 여기서 붙인다 */
    private static PageResponse<AdminMemberActivitiesResponse> mapMeme(MemberActivityKind kind,
            PageResponse<MemeMemberActivityResponse> page) {
        return new PageResponse<>(page.content().stream().map(row -> activity(kind, row.id(), row.createdAt(), row.title(),
                row.content(), row.hidden(), row.targetId(), row.targetName(), row.openable(), null)).toList(),
                page.page(), page.size(), page.totalElements(), page.totalPages(), page.hasNext());
    }

    private static PageResponse<AdminMemberActivitiesResponse> mapItem(MemberActivityKind kind,
            PageResponse<ItemMemberActivityResponse> page) {
        return new PageResponse<>(page.content().stream().map(row -> activity(kind, row.id(), row.createdAt(), row.title(),
                row.content(), row.hidden(), row.targetId(), row.targetName(), row.openable(), null)).toList(),
                page.page(), page.size(), page.totalElements(), page.totalPages(), page.hasNext());
    }

    private static PageResponse<AdminMemberActivitiesResponse> mapRating(MemberActivityKind kind,
            PageResponse<RatingMemberActivityResponse> page) {
        return new PageResponse<>(page.content().stream().map(row -> activity(kind, row.id(), row.createdAt(), row.title(),
                row.content(), row.hidden(), row.targetId(), row.targetName(), row.openable(), row.sentiment())).toList(),
                page.page(), page.size(), page.totalElements(), page.totalPages(), page.hasNext());
    }

    private static AdminMemberActivitiesResponse activity(MemberActivityKind kind, long id, LocalDateTime createdAt,
                                                          String title, String content, boolean hidden, long targetId,
                                                          String targetName, boolean openable, String sentiment) {
        return new AdminMemberActivitiesResponse(kind.slug(), id, createdAt, title, content, hidden, targetId,
                targetName, openable, sentiment);
    }

    @Override
    @Transactional
    public void sanction(SanctionMemberCommand command) {
        memberAdminService.sanction(command);
    }

    @Override
    @Transactional
    public void releaseSanction(Long memberId, Long sanctionId, Long adminId, String releaseType) {
        memberAdminService.releaseSanction(memberId, sanctionId, adminId, releaseType);
    }

    private static AdminMembersResponse toSummary(MemberAdminSummaryResponse member, MemeActivityCountsResponse meme,
                                                ItemActivityCountsResponse item, long reviews) {
        return new AdminMembersResponse(member.id(), member.nickname(), member.email(), member.admin(),
                member.sanctionId() != null, member.sanctionId(), member.createdAt(),
                meme.interpretations() + item.questions() + item.recommendations(),
                meme.comments() + item.comments(),
                reviews);
    }
}
