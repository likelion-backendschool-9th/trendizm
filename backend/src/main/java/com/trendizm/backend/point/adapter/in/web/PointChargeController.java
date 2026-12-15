package com.trendizm.backend.point.adapter.in.web;

import com.trendizm.backend.point.adapter.in.web.dto.ConfirmPointChargeRequest;
import com.trendizm.backend.point.adapter.in.web.dto.CreatePointChargeRequest;
import com.trendizm.backend.point.application.dto.PointsChargeRefundResponse;
import com.trendizm.backend.point.application.dto.PointsChargesConfirmResponse;
import com.trendizm.backend.point.application.dto.PointsChargesRefundableResponse;
import com.trendizm.backend.point.application.dto.PointsChargesResponse;
import com.trendizm.backend.point.application.port.PointChargeService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * PG 충전. 주문 만들기·결제 확인은 로그인이 필요하다.
 * 웹훅(POST /api/points/webhook)만 포트원 서버가 부르므로 로그인 없이 열려 있다(SecurityConfig). 서명 확인이 유일한 인증이다.
 */
@RestController
@RequestMapping("/api/points")
@RequiredArgsConstructor
public class PointChargeController {

    private final PointChargeService chargeService;

    /** 충전 주문 만들기. 응답의 orderId·orderName·amount로 포트원 결제창을 연다 */
    @PostMapping("/charges")
    @ResponseStatus(HttpStatus.CREATED)
    public PointsChargesResponse createCharge(@AuthenticationPrincipal(expression = "id") Long userId,
                                              @Valid @RequestBody CreatePointChargeRequest request) {
        return chargeService.createCharge(userId, request.amount());
    }

    /** 결제창이 끝나면 부른다. 결제가 확인되면 포인트를 지급하고 PAID 주문을 돌려준다 */
    @PostMapping("/charges/confirm")
    public PointsChargesConfirmResponse confirmCharge(@AuthenticationPrincipal(expression = "id") Long userId,
                                                      @Valid @RequestBody ConfirmPointChargeRequest request) {
        return chargeService.confirmCharge(userId, request.orderId());
    }

    /** 지금 직접 환불할 수 있는 충전(결제 확인 후 7일 안, 남은 포인트가 있음) */
    @GetMapping("/charges/refundable")
    public List<PointsChargesRefundableResponse> getRefundableCharges(@AuthenticationPrincipal(expression = "id") Long userId) {
        return chargeService.getRefundableCharges(userId);
    }

    /** 충전 환불. 그 충전에서 쓰고 남은 포인트만큼 결제를 일부 취소하고 REFUNDED 주문을 돌려준다 */
    @PostMapping("/charges/{chargeId}/refund")
    public PointsChargeRefundResponse refund(@AuthenticationPrincipal(expression = "id") Long userId,
                                             @PathVariable Long chargeId) {
        return chargeService.refund(userId, chargeId);
    }

    /** 포트원 웹훅. 서명은 원문 바이트로 확인하므로 본문을 객체로 바꾸지 않고 받는다 */
    @PostMapping("/webhook")
    public void webhook(@RequestBody byte[] body,
                        @RequestHeader(value = "webhook-id", required = false) String id,
                        @RequestHeader(value = "webhook-timestamp", required = false) String timestamp,
                        @RequestHeader(value = "webhook-signature", required = false) String signature) {
        chargeService.handleWebhook(body, id, timestamp, signature);
    }
}
