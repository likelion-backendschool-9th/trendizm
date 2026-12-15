package com.trendizm.backend.admin.adapter.in.web;

import com.trendizm.backend.admin.adapter.in.web.dto.RefundPointChargeRequest;
import com.trendizm.backend.admin.application.dto.AdminPointsChargeRefundResponse;
import com.trendizm.backend.admin.application.dto.AdminPointsChargeResolveResponse;
import com.trendizm.backend.admin.application.dto.AdminPointsChargeResponse;
import com.trendizm.backend.admin.application.dto.AdminPointsChargesResponse;
import com.trendizm.backend.admin.application.port.AdminPointService;
import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.point.application.dto.AdminPointsStatsResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 포인트 관리. /api/admin/**은 ADMIN만 쓸 수 있다 */
@RestController
@RequestMapping("/api/admin/points")
@RequiredArgsConstructor
public class AdminPointController {

    private final AdminPointService pointService;

    /**
     * 충전 목록(최신순). 결제 대기(READY)는 빠진다.
     * filter는 all(기본), granted, refunding, refunded, not_granted.
     * 예: GET /api/admin/points/charges?filter=refunding&amp;q=point-&amp;page=0&amp;size=20
     */
    @GetMapping("/charges")
    public AdminPointsChargesResponse getCharges(
            @RequestParam(defaultValue = "all") String filter,
            @RequestParam(required = false)
            @Size(max = 100, message = "검색어는 100자 이하여야 합니다.")
            @Pattern(regexp = TextPattern.NO_CONTROL, message = "검색어에 쓸 수 없는 문자가 들어 있습니다.") String q,
            // page * size가 int 범위를 넘으면 Spring Data가 예외를 던져 500이 된다
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page는 1000000 이하여야 합니다.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 100, message = "size는 100 이하여야 합니다.") int size) {
        return pointService.getCharges(filter, q, page, size);
    }

    /** 이번 달 충전·환불 금액, 환불 중 건수, 취소가 필요한 건수 */
    @GetMapping("/stats")
    public AdminPointsStatsResponse getStats() {
        return pointService.getStats();
    }

    /** 충전 하나. 환불할 수 있는 금액을 포함한다 */
    @GetMapping("/charges/{chargeId}")
    public AdminPointsChargeResponse getCharge(@PathVariable Long chargeId) {
        return pointService.getCharge(chargeId);
    }

    /**
     * 지급된 충전은 환불, 금액 불일치(PAID + NOT_GRANTED)는 결제 취소.
     * 예: POST /api/admin/points/charges/3/refund { "reason": "중복 결제" }
     */
    @PostMapping("/charges/{chargeId}/refund")
    public AdminPointsChargeRefundResponse refund(@PathVariable Long chargeId,
                                          @Valid @RequestBody RefundPointChargeRequest request,
                                          @AuthenticationPrincipal(expression = "id") Long adminId) {
        return pointService.refund(chargeId, adminId, request.reason());
    }

    /** 환불 중인 충전을 포트원에 다시 확인한다 */
    @PostMapping("/charges/{chargeId}/resolve")
    public AdminPointsChargeResolveResponse resolve(@PathVariable Long chargeId) {
        return pointService.resolve(chargeId);
    }
}
