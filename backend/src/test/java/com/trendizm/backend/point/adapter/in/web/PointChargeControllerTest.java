package com.trendizm.backend.point.adapter.in.web;

import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.auth.adapter.out.security.CustomUserDetails;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.point.application.dto.PointsChargesResponse;
import com.trendizm.backend.point.application.exception.PointErrorCode;
import com.trendizm.backend.point.application.port.PointChargeService;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PointChargeController.class)
@Import(SecurityConfig.class)
class PointChargeControllerTest {

    private static final CustomUserDetails LOGIN_USER = new CustomUserDetails(7L, "member@test.com", "encoded", List.of());

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PointChargeService chargeService;

    @Test
    @DisplayName("충전 주문을 만들면 201과 결제창에 넘길 주문 번호·이름·금액을 준다")
    void 주문_만들기() throws Exception {
        given(chargeService.createCharge(7L, 5000)).willReturn(new PointsChargesResponse(
                1L, "point-abc", "트렌디즘 포인트 5,000P", 5000, "READY", "READY", "PENDING", LocalDateTime.now(), null, 0, null));

        mockMvc.perform(post("/api/points/charges").with(user(LOGIN_USER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":5000}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderId").value("point-abc"))
                .andExpect(jsonPath("$.orderName").value("트렌디즘 포인트 5,000P"))
                .andExpect(jsonPath("$.status").value("READY"));
    }

    @Test
    @DisplayName("금액이 없으면 400이고, 주문 번호 모양이 다르면 서비스를 부르지 않는다")
    void 입력_검사() throws Exception {
        mockMvc.perform(post("/api/points/charges").with(user(LOGIN_USER))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/points/charges/confirm").with(user(LOGIN_USER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"orderId\":\"point-1\\u0000\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(chargeService);
    }

    @Test
    @DisplayName("결제 확인이 아직이면 409 POINT_CHARGE_NOT_PAID")
    void 결제_확인_전() throws Exception {
        given(chargeService.confirmCharge(7L, "point-abc"))
                .willThrow(new BusinessException(PointErrorCode.POINT_CHARGE_NOT_PAID));

        mockMvc.perform(post("/api/points/charges/confirm").with(user(LOGIN_USER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"orderId\":\"point-abc\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("POINT_CHARGE_NOT_PAID"));
    }

    @Test
    @DisplayName("웹훅은 로그인 없이 받고, 본문은 받은 바이트 그대로 헤더와 함께 넘긴다")
    void 웹훅() throws Exception {
        String body = "{\"type\":\"Transaction.Paid\",  \"data\":{\"paymentId\":\"point-abc\"}}";

        mockMvc.perform(post("/api/points/webhook")
                        .contentType(MediaType.APPLICATION_JSON).content(body)
                        .header("webhook-id", "msg-1")
                        .header("webhook-timestamp", "1796353200")
                        .header("webhook-signature", "v1,abc"))
                .andExpect(status().isOk());

        verify(chargeService).handleWebhook(aryEq(body.getBytes(StandardCharsets.UTF_8)),
                eq("msg-1"), eq("1796353200"), eq("v1,abc"));
    }

    @Test
    @DisplayName("웹훅 서명이 틀리면 400 POINT_WEBHOOK_INVALID")
    void 웹훅_거절() throws Exception {
        willThrow(new BusinessException(PointErrorCode.POINT_WEBHOOK_INVALID))
                .given(chargeService).handleWebhook(any(), eq("msg-1"), eq("1"), eq("v1,bad"));

        mockMvc.perform(post("/api/points/webhook")
                        .contentType(MediaType.APPLICATION_JSON).content("{}")
                        .header("webhook-id", "msg-1")
                        .header("webhook-timestamp", "1")
                        .header("webhook-signature", "v1,bad"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("POINT_WEBHOOK_INVALID"));
    }
}
