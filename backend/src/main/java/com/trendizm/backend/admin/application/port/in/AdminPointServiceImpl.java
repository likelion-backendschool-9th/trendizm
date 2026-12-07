package com.trendizm.backend.admin.application.port.in;

import com.trendizm.backend.admin.application.dto.AdminPointChargeDetail;
import com.trendizm.backend.admin.application.dto.AdminPointChargeSummary;
import com.trendizm.backend.admin.application.exception.AdminErrorCode;
import com.trendizm.backend.admin.application.port.AdminPointService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.member.application.dto.MemberContact;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.point.application.dto.PointChargeAdminDetail;
import com.trendizm.backend.point.application.dto.PointChargeAdminItem;
import com.trendizm.backend.point.application.dto.PointChargeAdminStats;
import com.trendizm.backend.point.application.port.PointChargeQueryService;
import com.trendizm.backend.point.application.port.PointChargeService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminPointServiceImpl implements AdminPointService {

    /** 닉네임·이메일로 찾는 회원 id 상한. 그 이상은 충전 검색에 넘기지 않는다 */
    private static final int MEMBER_MATCH_LIMIT = 100;

    private static final Set<String> FILTERS = Set.of("all", "granted", "refunding", "refunded", "not_granted");

    private final PointChargeQueryService chargeQueryService;
    private final PointChargeService chargeService;
    private final MemberService memberService;

    @Override
    public PageResponse<AdminPointChargeSummary> getCharges(String filter, String keyword, int page, int size) {
        String query = searchKeyword(keyword);
        List<Long> userIds = query == null ? List.of() : memberService.findIdsByNicknameOrEmail(query, MEMBER_MATCH_LIMIT);
        PageResponse<PointChargeAdminItem> found = chargeQueryService.search(requireFilter(filter), query, userIds, page, size);
        Map<Long, MemberContact> members = memberService.getMemberContacts(
                found.content().stream().map(PointChargeAdminItem::userId).toList());
        List<AdminPointChargeSummary> rows = found.content().stream()
                .map(item -> AdminPointChargeSummary.of(item, members.get(item.userId())))
                .toList();
        return new PageResponse<>(rows, found.page(), found.size(), found.totalElements(), found.totalPages(), found.hasNext());
    }

    @Override
    public PointChargeAdminStats getStats() {
        return chargeQueryService.getStats();
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public AdminPointChargeDetail getCharge(Long chargeId) {
        return toDetail(chargeQueryService.getCharge(chargeId));
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public AdminPointChargeDetail refund(Long chargeId, Long adminId, String reason) {
        chargeService.refundByAdmin(chargeId, adminId, reason);
        return getCharge(chargeId);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public AdminPointChargeDetail resolve(Long chargeId) {
        chargeService.resolvePendingRefund(chargeId);
        return getCharge(chargeId);
    }

    private AdminPointChargeDetail toDetail(PointChargeAdminDetail charge) {
        List<Long> ids = charge.refundedBy() == null
                ? List.of(charge.userId())
                : List.of(charge.userId(), charge.refundedBy());
        Map<Long, MemberContact> members = memberService.getMemberContacts(ids);
        return AdminPointChargeDetail.of(charge, members.get(charge.userId()),
                charge.refundedBy() == null ? null : members.get(charge.refundedBy()));
    }

    private static String requireFilter(String filter) {
        if (filter == null || !FILTERS.contains(filter)) {
            throw new BusinessException(AdminErrorCode.ADMIN_INVALID_POINT_FILTER);
        }
        return filter;
    }

    /** 앞뒤의 보이지 않는 글자를 지운다. 비면 검색하지 않는다 */
    private static String searchKeyword(String keyword) {
        String stripped = AdminSearchKeyword.strip(keyword);
        if (stripped == null || stripped.isEmpty()) {
            return null;
        }
        return stripped;
    }
}
