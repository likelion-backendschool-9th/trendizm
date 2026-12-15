package com.trendizm.backend.admin.application.port.in;

import com.trendizm.backend.admin.application.dto.AdminPointChargeSummaryResponse;
import com.trendizm.backend.admin.application.dto.AdminPointsChargeRefundResponse;
import com.trendizm.backend.admin.application.dto.AdminPointsChargeResolveResponse;
import com.trendizm.backend.admin.application.dto.AdminPointsChargeResponse;
import com.trendizm.backend.admin.application.dto.AdminPointsChargesResponse;
import com.trendizm.backend.admin.application.port.AdminPointService;
import com.trendizm.backend.admin.application.port.in.lib.AdminSearchKeyword;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.member.application.dto.MemberContactResponse;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.point.application.dto.AdminPointsStatsResponse;
import com.trendizm.backend.point.application.dto.PointChargeAdminDetailResponse;
import com.trendizm.backend.point.application.dto.PointChargeAdminItemResponse;
import com.trendizm.backend.point.application.port.PointChargeQueryService;
import com.trendizm.backend.point.application.port.PointChargeService;
import java.util.List;
import java.util.Map;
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

    private final PointChargeQueryService chargeQueryService;
    private final PointChargeService chargeService;
    private final MemberService memberService;

    @Override
    public AdminPointsChargesResponse getCharges(String filter, String keyword, int page, int size) {
        String query = searchKeyword(keyword);
        List<Long> userIds = query == null ? List.of() : memberService.findIdsByNicknameOrEmail(query, MEMBER_MATCH_LIMIT);
        PageResponse<PointChargeAdminItemResponse> found = chargeQueryService.search(filter, query, userIds, page, size);
        Map<Long, MemberContactResponse> members = memberService.getMemberContacts(
                found.content().stream().map(PointChargeAdminItemResponse::userId).toList());
        List<AdminPointChargeSummaryResponse> rows = found.content().stream()
                .map(item -> AdminPointChargeSummaryResponse.of(item, members.get(item.userId())))
                .toList();
        return new AdminPointsChargesResponse(
                new PageResponse<>(rows, found.page(), found.size(), found.totalElements(), found.totalPages(), found.hasNext()),
                userIds.size() >= MEMBER_MATCH_LIMIT);
    }

    @Override
    public AdminPointsStatsResponse getStats() {
        return chargeQueryService.getStats();
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public AdminPointsChargeResponse getCharge(Long chargeId) {
        return toDetail(chargeQueryService.getCharge(chargeId), AdminPointsChargeResponse::of);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public AdminPointsChargeRefundResponse refund(Long chargeId, Long adminId, String reason) {
        chargeService.refundByAdmin(chargeId, adminId, reason);
        return toDetail(chargeQueryService.getCharge(chargeId), AdminPointsChargeRefundResponse::of);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public AdminPointsChargeResolveResponse resolve(Long chargeId) {
        chargeService.resolvePendingRefund(chargeId);
        return toDetail(chargeQueryService.getCharge(chargeId), AdminPointsChargeResolveResponse::of);
    }

    /** 충전 상세에 충전한 회원과 환불한 관리자의 연락처를 붙여 URL별 응답을 만든다 */
    private <R> R toDetail(PointChargeAdminDetailResponse charge, DetailFactory<R> factory) {
        List<Long> ids = charge.refundedBy() == null
                ? List.of(charge.userId())
                : List.of(charge.userId(), charge.refundedBy());
        Map<Long, MemberContactResponse> members = memberService.getMemberContacts(ids);
        return factory.of(charge, members.get(charge.userId()),
                charge.refundedBy() == null ? null : members.get(charge.refundedBy()));
    }

    /** URL별 상세 응답의 of(충전, 충전한 회원, 환불한 관리자) */
    private interface DetailFactory<R> {

        R of(PointChargeAdminDetailResponse charge, MemberContactResponse member, MemberContactResponse admin);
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
