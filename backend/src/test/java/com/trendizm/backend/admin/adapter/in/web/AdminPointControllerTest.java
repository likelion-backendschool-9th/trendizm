package com.trendizm.backend.admin.adapter.in.web;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.admin.application.dto.AdminPointsChargeRefundResponse;
import com.trendizm.backend.admin.application.dto.AdminPointsChargeResponse;
import com.trendizm.backend.admin.application.dto.AdminPointChargeSummaryResponse;
import com.trendizm.backend.admin.application.port.AdminPointService;
import com.trendizm.backend.auth.adapter.out.security.CustomUserDetails;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.admin.application.dto.AdminPointsChargesResponse;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.point.application.dto.AdminPointsStatsResponse;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(AdminPointController.class)
@Import(SecurityConfig.class)
class AdminPointControllerTest {

    private static final RequestPostProcessor ADMIN = user(new CustomUserDetails(
            7L, "admin@test.com", "encoded", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));

    private static final LocalDateTime APPROVED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminPointService pointService;

    @Test
    @DisplayName("충전 목록: filter·page·size 기본값은 all, 0, 20이고 q는 없어도 된다")
    void 목록() throws Exception {
        AdminPointChargeSummaryResponse row = new AdminPointChargeSummaryResponse(
                3L, "point-3", "김밈", 5_000, APPROVED_AT, "PAID", "GRANTED", false);
        when(pointService.getCharges("all", null, 0, 20))
                .thenReturn(new AdminPointsChargesResponse(new PageResponse<>(List.of(row), 0, 20, 1, 1, false), true));

        mockMvc.perform(get("/api/admin/points/charges").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.charges.content[0].orderId").value("point-3"))
                .andExpect(jsonPath("$.charges.content[0].nickname").value("김밈"))
                .andExpect(jsonPath("$.charges.content[0].grantStatus").value("GRANTED"))
                .andExpect(jsonPath("$.charges.totalElements").value(1))
                .andExpect(jsonPath("$.memberSearchTruncated").value(true));
    }

    @Test
    @DisplayName("page·size가 범위를 벗어나거나, 검색어가 100자를 넘거나 제어 문자가 있으면 400이고 서비스를 부르지 않는다")
    void 잘못된_목록_요청() throws Exception {
        mockMvc.perform(get("/api/admin/points/charges").param("page", "-1").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/points/charges").param("page", "1000001").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/points/charges").param("size", "0").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/points/charges").param("size", "101").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/points/charges").param("q", "a".repeat(101)).with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/points/charges").param("q", "a\u0000b").with(ADMIN)).andExpect(status().isBadRequest());

        verifyNoInteractions(pointService);
    }

    @Test
    @DisplayName("현황 숫자를 준다")
    void 현황() throws Exception {
        when(pointService.getStats()).thenReturn(new AdminPointsStatsResponse(12_000, 3_000, 2, 1));

        mockMvc.perform(get("/api/admin/points/stats").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlyChargeAmount").value(12_000))
                .andExpect(jsonPath("$.monthlyRefundAmount").value(3_000))
                .andExpect(jsonPath("$.refundingCount").value(2))
                .andExpect(jsonPath("$.cancelRequiredCount").value(1));
    }

    @Test
    @DisplayName("환불은 로그인한 관리자 id와 사유를 넘긴다. 사유가 없거나 201자이거나 제어 문자면 400")
    void 환불() throws Exception {
        when(pointService.refund(3L, 7L, "중복 결제")).thenReturn(refundDetail());

        mockMvc.perform(post("/api/admin/points/charges/3/refund")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"중복 결제\"}")
                        .with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refundableAmount").value(700));
        verify(pointService).refund(3L, 7L, "중복 결제");

        for (String body : new String[] {"{}", "{\"reason\":\"\"}", "{\"reason\":\"   \"}",
                "{\"reason\":\"" + "가".repeat(201) + "\"}", "{\"reason\":\"사유\\u0000\"}"}) {
            mockMvc.perform(post("/api/admin/points/charges/3/refund")
                    .contentType(MediaType.APPLICATION_JSON).content(body).with(ADMIN))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("로그인하지 않으면 401, 관리자가 아니면 403이고 서비스를 부르지 않는다")
    void 관리자만() throws Exception {
        RequestPostProcessor member = user("member").roles("USER");
        for (String path : new String[] {"/api/admin/points/charges", "/api/admin/points/stats",
                "/api/admin/points/charges/3"}) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(member)).andExpect(status().isForbidden());
        }
        mockMvc.perform(post("/api/admin/points/charges/3/refund")
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"사유\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/points/charges/3/refund")
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"사유\"}").with(member))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/points/charges/3/resolve")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/points/charges/3/resolve").with(member)).andExpect(status().isForbidden());

        verifyNoInteractions(pointService);
    }

    private static AdminPointsChargeResponse detail() {
        return new AdminPointsChargeResponse(3L, "point-3", "김밈", "kim@test.com", 1_000, "PAID", "GRANTED", false,
                APPROVED_AT, 0, null, null, null, null, 700);
    }

    private static AdminPointsChargeRefundResponse refundDetail() {
        return new AdminPointsChargeRefundResponse(3L, "point-3", "김밈", "kim@test.com", 1_000, "PAID", "GRANTED", false,
                APPROVED_AT, 0, null, null, null, null, 700);
    }
}
