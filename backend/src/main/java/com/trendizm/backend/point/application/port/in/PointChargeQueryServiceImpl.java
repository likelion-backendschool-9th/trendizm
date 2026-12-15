package com.trendizm.backend.point.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.point.application.dto.AdminPointsStatsResponse;
import com.trendizm.backend.point.application.dto.PointChargeAdminDetailResponse;
import com.trendizm.backend.point.application.dto.PointChargeAdminItemResponse;
import com.trendizm.backend.point.application.exception.PointErrorCode;
import com.trendizm.backend.point.application.port.PointChargeQueryService;
import com.trendizm.backend.point.application.port.out.PointChargeRepository;
import com.trendizm.backend.point.application.port.out.PointLotRepository;
import com.trendizm.backend.point.application.port.out.PointWalletRepository;
import com.trendizm.backend.point.application.port.out.external.PaymentGateway;
import com.trendizm.backend.point.domain.enums.GrantStatus;
import com.trendizm.backend.point.domain.enums.PaymentStatus;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 충전 조회. 상세에서 PG 금액을 물을 때만 트랜잭션 밖에서 조회한다 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PointChargeQueryServiceImpl implements PointChargeQueryService {

    private static final Set<String> FILTERS = Set.of("all", "granted", "refunding", "refunded", "not_granted");

    /** 주문번호 검색만 할 때 IN에 넣는 없는 회원 id. 빈 목록이면 쿼리가 깨진다 */
    private static final List<Long> NO_MEMBER = List.of(-1L);

    private static final Sort LATEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final PointChargeRepository chargeRepository;
    private final PointLotRepository lotRepository;
    private final PointWalletRepository walletRepository;
    private final PaymentGateway paymentGateway;
    private final Clock clock;

    @Override
    public PageResponse<PointChargeAdminItemResponse> search(String filter, String keyword, List<Long> userIds, int page, int size) {
        String normalized = requireFilter(filter);
        String query = keyword == null ? "" : keyword;
        List<Long> members = query.isEmpty() || userIds == null || userIds.isEmpty() ? NO_MEMBER : userIds;
        return PageResponse.from(
                chargeRepository.searchForAdmin(normalized, query, members, PageRequest.of(page, size, LATEST_FIRST)),
                PointChargeAdminItemResponse::from);
    }

    @Override
    public AdminPointsStatsResponse getStats() {
        LocalDateTime from = monthStart();
        LocalDateTime to = from.plusMonths(1);
        return new AdminPointsStatsResponse(
                amount(chargeRepository.sumAmountApprovedBetween(from, to)),
                amount(chargeRepository.sumRefundedBetween(from, to)),
                chargeRepository.countRefunding(),
                chargeRepository.countCancelRequired());
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PointChargeAdminDetailResponse getCharge(Long chargeId) {
        PointChargeAdminItemResponse item = chargeRepository.findById(chargeId)
                .map(PointChargeAdminItemResponse::from)
                .orElseThrow(() -> new BusinessException(PointErrorCode.POINT_CHARGE_NOT_FOUND));
        return PointChargeAdminDetailResponse.of(item, refundable(item));
    }

    /**
     * 실제 처리(refundByAdmin)와 같은 기준이다.
     * 지급됐으면 min(그 충전에서 남은 포인트, 지갑 잔액), 금액 불일치면 PG에서 아직 하나도 취소되지 않은 결제 금액, 그 밖은 0.
     * PG에 연결하지 못했을 때만 null(다시 열면 바뀔 수 있음). 0은 "환불·취소할 돈이 없음"이다
     */
    private Integer refundable(PointChargeAdminItemResponse item) {
        if (GrantStatus.GRANTED.name().equals(item.grantStatus())) {
            int remaining = lotRepository.findByChargeId(item.id()).map(lot -> lot.getRemaining()).orElse(0);
            int balance = walletRepository.findByUserId(item.userId()).map(wallet -> wallet.getBalance()).orElse(0);
            return Math.min(remaining, balance);
        }
        if (!GrantStatus.NOT_GRANTED.name().equals(item.grantStatus())) {
            return 0;
        }
        if (item.refundedAmount() > 0) {
            return item.refundedAt() == null ? item.refundedAmount() : 0;
        }
        if (!PaymentStatus.PAID.name().equals(item.paymentStatus())) {
            return 0;
        }
        // PG가 응답하지 않아도 상세(주문번호·회원 등)는 보여 준다. 취소할 때는 refundByAdmin이 PG에 다시 확인한다
        // 결제 취소(processVoid)는 결제 완료이고 아직 하나도 취소되지 않은 결제만 취소한다. 포트원에 없거나 이미 취소됐으면 0
        try {
            return paymentGateway.findPayment(item.orderId())
                    .map(payment -> payment.isPaid() && payment.cancelledAmount() == 0
                            && payment.totalAmount() > 0 && payment.totalAmount() <= Integer.MAX_VALUE
                            ? (int) payment.totalAmount() : 0)
                    .orElse(0);
        } catch (BusinessException e) {
            return null;
        }
    }

    private static String requireFilter(String filter) {
        if (filter == null || !FILTERS.contains(filter)) {
            throw new BusinessException(PointErrorCode.POINT_CHARGE_FILTER_INVALID);
        }
        return filter;
    }

    /** 이번 달 1일 0시. 결제 확인 시각(approvedAt)과 같이 서버 시간대로 자른다 */
    private LocalDateTime monthStart() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault())
                .toLocalDate().withDayOfMonth(1).atStartOfDay();
    }

    private static long amount(Long sum) {
        return sum == null ? 0 : sum;
    }
}
