package com.trendizm.backend.admin.adapter.in.web;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.admin.application.dto.AdminMemberSummary;
import com.trendizm.backend.admin.application.port.AdminMemberService;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.member.application.dto.MemberAdminStats;
import com.trendizm.backend.member.application.exception.MemberErrorCode;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(AdminMemberController.class)
@Import(SecurityConfig.class)
class AdminMemberControllerTest {

    private static final RequestPostProcessor ADMIN = SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminMemberService memberService;

    private static MockHttpServletRequestBuilder suspension(Long id, String body) {
        return put("/api/admin/members/{id}/suspension", id).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    @DisplayName("회원 목록: status·page·size 기본값은 all, 0, 20이고 q는 없어도 된다")
    void 목록() throws Exception {
        AdminMemberSummary member = new AdminMemberSummary(3L, "김밈", "kim@test.com", false, true, null, 4, 3, 1);
        when(memberService.getMembers("all", null, 0, 20)).thenReturn(new PageResponse<>(List.of(member), 0, 20, 1, 1, false));

        mockMvc.perform(get("/api/admin/members").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].nickname").value("김밈"))
                .andExpect(jsonPath("$.content[0].suspended").value(true))
                .andExpect(jsonPath("$.content[0].postCount").value(4))
                .andExpect(jsonPath("$.content[0].password").doesNotExist())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("page·size가 범위를 벗어나거나, 검색어가 100자를 넘거나 제어 문자가 있으면 400이고 서비스를 부르지 않는다")
    void 잘못된_목록_요청() throws Exception {
        mockMvc.perform(get("/api/admin/members").param("page", "-1").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/members").param("page", "1000001").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/members").param("size", "101").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/members").param("q", "a".repeat(101)).with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/members").param("q", "a\u0000b").with(ADMIN)).andExpect(status().isBadRequest());

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("회원 수를 준다")
    void 회원_수() throws Exception {
        when(memberService.getStats()).thenReturn(new MemberAdminStats(12, 10, 2));

        mockMvc.perform(get("/api/admin/members/stats").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(12))
                .andExpect(jsonPath("$.active").value(10))
                .andExpect(jsonPath("$.suspended").value(2));
    }

    @Test
    @DisplayName("이용 제한·해제 (204). suspended가 없으면 400, 관리자 계정이면 409 MEMBER_ADMIN_SUSPENSION")
    void 이용_제한() throws Exception {
        mockMvc.perform(suspension(3L, "{\"suspended\":true}").with(ADMIN)).andExpect(status().isNoContent());
        verify(memberService).changeSuspension(3L, true);
        mockMvc.perform(suspension(3L, "{}").with(ADMIN)).andExpect(status().isBadRequest());

        doThrow(new BusinessException(MemberErrorCode.MEMBER_ADMIN_SUSPENSION)).when(memberService).changeSuspension(4L, true);
        mockMvc.perform(suspension(4L, "{\"suspended\":true}").with(ADMIN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEMBER_ADMIN_SUSPENSION"));
    }

    @Test
    @DisplayName("로그인하지 않으면 401, 관리자가 아니면 403이고 서비스를 부르지 않는다")
    void 관리자만() throws Exception {
        RequestPostProcessor member = user("member").roles("USER");
        for (String path : new String[] {"/api/admin/members", "/api/admin/members/stats"}) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(member)).andExpect(status().isForbidden());
        }
        mockMvc.perform(suspension(3L, "{\"suspended\":true}")).andExpect(status().isUnauthorized());
        mockMvc.perform(suspension(3L, "{\"suspended\":true}").with(member)).andExpect(status().isForbidden());

        verifyNoInteractions(memberService);
    }
}
