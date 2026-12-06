package com.trendizm.backend.admin.application.port.in;

import com.trendizm.backend.accuse.application.dto.ReceivedAccuseResponse;
import com.trendizm.backend.accuse.application.dto.ReceivedAccuseStats;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.admin.application.dto.AdminMemberSummary;
import com.trendizm.backend.admin.application.dto.AdminReceivedAccuse;
import com.trendizm.backend.admin.application.dto.AdminReceivedAccuses;
import com.trendizm.backend.admin.application.port.AdminMemberService;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.item.application.dto.ItemActivityCounts;
import com.trendizm.backend.item.application.port.ItemModerationService;
import com.trendizm.backend.lookup.application.dto.MemeActivityCounts;
import com.trendizm.backend.lookup.application.port.MemeAdminService;
import com.trendizm.backend.member.application.dto.MemberAdminStats;
import com.trendizm.backend.member.application.dto.MemberAdminSummary;
import com.trendizm.backend.member.application.dto.MemberSanctionHistory;
import com.trendizm.backend.member.application.dto.SanctionMemberCommand;
import com.trendizm.backend.member.application.port.MemberAdminService;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.rating.application.port.RatingModerationService;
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
    public PageResponse<AdminMemberSummary> getMembers(String status, String keyword, int page, int size) {
        PageResponse<MemberAdminSummary> members = memberAdminService.getMembers(status, keyword, page, size);
        List<Long> ids = members.content().stream().map(MemberAdminSummary::id).toList();
        Map<Long, MemeActivityCounts> memes = memeAdminService.getActivityCounts(ids);
        Map<Long, ItemActivityCounts> items = itemModerationService.getActivityCounts(ids);
        Map<Long, Long> reviews = ratingModerationService.getReviewCounts(ids);
        List<AdminMemberSummary> content = members.content().stream()
                .map(member -> toSummary(member, memes.get(member.id()), items.get(member.id()),
                        reviews.getOrDefault(member.id(), 0L)))
                .toList();
        return new PageResponse<>(content, members.page(), members.size(), members.totalElements(),
                members.totalPages(), members.hasNext());
    }

    @Override
    public MemberAdminStats getStats() {
        return memberAdminService.getStats();
    }

    @Override
    public MemberSanctionHistory getSanctions(Long memberId) {
        return memberAdminService.getSanctions(memberId);
    }

    /**
     * 회원이 있는지 먼저 본다(없는 id로 빈 목록을 주지 않게). 요약과 목록은 accuse가 회원 기준 인덱스로 센다.
     * 전체 수는 목록의 totalElements를 써서 요약과 목록의 숫자가 어긋나지 않게 한다
     */
    @Override
    public AdminReceivedAccuses getReceivedAccuses(Long memberId, int page, int size) {
        memberService.getMember(memberId);
        ReceivedAccuseStats stats = accuseService.getReceivedAccuseStats(memberId);
        PageResponse<ReceivedAccuseResponse> accuses = accuseService.getReceivedAccuses(memberId, page, size);
        List<AdminReceivedAccuse> content = accuses.content().stream().map(AdminReceivedAccuse::of).toList();
        return new AdminReceivedAccuses(accuses.totalElements(), stats.open(), stats.actioned(), stats.adMarked(),
                new PageResponse<>(content, accuses.page(), accuses.size(), accuses.totalElements(),
                        accuses.totalPages(), accuses.hasNext()));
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

    private static AdminMemberSummary toSummary(MemberAdminSummary member, MemeActivityCounts meme,
                                                ItemActivityCounts item, long reviews) {
        return new AdminMemberSummary(member.id(), member.nickname(), member.email(), member.admin(),
                member.sanctionId() != null, member.sanctionId(), member.createdAt(),
                meme.interpretations() + item.questions() + item.recommendations(),
                meme.comments() + item.comments(),
                reviews);
    }
}
