package com.trendizm.backend.admin.adapter.in.web;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.admin.application.dto.AdminMemberActivitiesCountsResponse;
import com.trendizm.backend.admin.application.dto.AdminMemberActivitiesResponse;
import com.trendizm.backend.admin.application.dto.AdminMembersResponse;
import com.trendizm.backend.admin.application.port.AdminMemberService;
import com.trendizm.backend.auth.adapter.out.security.CustomUserDetails;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.member.application.dto.AdminMemberSanctionsResponse;
import com.trendizm.backend.member.application.dto.AdminMembersStatsResponse;
import com.trendizm.backend.member.application.dto.command.SanctionMemberCommand;
import com.trendizm.backend.member.application.exception.MemberErrorCode;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(AdminMemberController.class)
@Import(SecurityConfig.class)
class AdminMemberControllerTest {

    private static final RequestPostProcessor ADMIN = SecurityMockMvcRequestPostProcessors.user(
            new CustomUserDetails(7L, "admin@test.com", "encoded", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminMemberService memberService;

    private static MockHttpServletRequestBuilder sanction(String body) {
        return post("/api/admin/members/3/sanctions").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static MockHttpServletRequestBuilder release(String body) {
        return post("/api/admin/members/3/sanctions/12/release").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    @DisplayName("회원 목록: status·page·size 기본값은 all, 0, 20이고 q는 없어도 된다")
    void 목록() throws Exception {
        AdminMembersResponse member = new AdminMembersResponse(3L, "김밈", "kim@test.com", false, true, 12L, null, 4, 3, 1);
        when(memberService.getMembers("all", null, 0, 20)).thenReturn(new PageResponse<>(List.of(member), 0, 20, 1, 1, false));

        mockMvc.perform(get("/api/admin/members").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].nickname").value("김밈"))
                .andExpect(jsonPath("$.content[0].suspended").value(true))
                .andExpect(jsonPath("$.content[0].sanctionId").value(12))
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
    @DisplayName("받은 신고: page·size가 범위를 벗어나면 400이고 서비스를 부르지 않는다")
    void 잘못된_받은_신고_요청() throws Exception {
        String path = "/api/admin/members/3/accuses";
        mockMvc.perform(get(path).param("page", "-1").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get(path).param("page", "1000001").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get(path).param("size", "0").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get(path).param("size", "101").with(ADMIN)).andExpect(status().isBadRequest());

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("회원 수를 준다")
    void 회원_수() throws Exception {
        when(memberService.getStats()).thenReturn(new AdminMembersStatsResponse(12, 10, 2));

        mockMvc.perform(get("/api/admin/members/stats").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(12))
                .andExpect(jsonPath("$.active").value(10))
                .andExpect(jsonPath("$.suspended").value(2));
    }

    @Test
    @DisplayName("이용 제한 (204): 로그인한 관리자를 제한한 사람으로 넘긴다. 기간·사유가 없거나 내용이 500자를 넘거나 제어 문자가 있으면 400")
    void 이용_제한() throws Exception {
        mockMvc.perform(sanction("{\"period\":\"7d\",\"reason\":\"etc\",\"detail\":\"내용\"}").with(ADMIN))
                .andExpect(status().isNoContent());
        verify(memberService).sanction(new SanctionMemberCommand(3L, 7L, "7d", "etc", "내용"));

        for (String body : new String[] {"{}", "{\"period\":\"7d\"}", "{\"reason\":\"abuse\",\"period\":\" \"}",
                "{\"period\":\"7d\",\"reason\":\"etc\",\"detail\":\"" + "가".repeat(501) + "\"}",
                "{\"period\":\"7d\",\"reason\":\"etc\",\"detail\":\"가\\u0000\"}"}) {
            mockMvc.perform(sanction(body).with(ADMIN)).andExpect(status().isBadRequest());
        }
        verifyNoMoreInteractions(memberService);
    }

    @Test
    @DisplayName("제한을 일찍 풀기 (204). 이유가 없으면 400, 이미 풀렸으면 409 MEMBER_SANCTION_ENDED")
    void 일찍_풀기() throws Exception {
        mockMvc.perform(release("{\"type\":\"early\"}").with(ADMIN)).andExpect(status().isNoContent());
        verify(memberService).releaseSanction(3L, 12L, 7L, "early");
        mockMvc.perform(release("{}").with(ADMIN)).andExpect(status().isBadRequest());

        doThrow(new BusinessException(MemberErrorCode.MEMBER_SANCTION_ENDED))
                .when(memberService).releaseSanction(3L, 12L, 7L, "canceled");
        mockMvc.perform(release("{\"type\":\"canceled\"}").with(ADMIN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEMBER_SANCTION_ENDED"));
    }

    @Test
    @DisplayName("제재 이력과 위반 횟수, 사유별 최근 1년 횟수와 권장 기간을 준다")
    void 제재_이력() throws Exception {
        when(memberService.getSanctions(3L)).thenReturn(new AdminMemberSanctionsResponse(1, 1,
                List.of(new AdminMemberSanctionsResponse.ReasonCount("abuse", "욕설·비방", false, 1, "3d")),
                List.of(new AdminMemberSanctionsResponse.Entry(
                12L, "abuse", "욕설·비방", null, LocalDateTime.of(2026, 12, 3, 18, 0), null, true, null, null, null))));

        mockMvc.perform(get("/api/admin/members/3/sanctions").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.violationCount").value(1))
                .andExpect(jsonPath("$.sanctions[0].reasonLabel").value("욕설·비방"))
                .andExpect(jsonPath("$.sanctions[0].active").value(true))
                .andExpect(jsonPath("$.recentViolationCount").value(1))
                .andExpect(jsonPath("$.reasons[0].recentCount").value(1))
                .andExpect(jsonPath("$.reasons[0].recommendedPeriod").value("3d"));
    }

    @Test
    @DisplayName("활동 수와 목록: kind·page·size 기본값은 없고 0, 10이다")
    void 활동() throws Exception {
        when(memberService.getActivityCounts(3L)).thenReturn(new AdminMemberActivitiesCountsResponse(2, 1, 3, 4, 5, 6));
        when(memberService.getActivities(3L, "meme-opinion", 0, 10)).thenReturn(new PageResponse<>(
                List.of(new AdminMemberActivitiesResponse("meme-opinion", 9L, LocalDateTime.of(2026, 12, 1, 9, 0),
                        "뜻", "본문", false, 4L, "단어", true, null)),
                0, 10, 1, 1, false));

        mockMvc.perform(get("/api/admin/members/3/activities/counts").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memeOpinion").value(2))
                .andExpect(jsonPath("$.ratingReview").value(6));
        mockMvc.perform(get("/api/admin/members/3/activities").param("kind", "meme-opinion").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].kind").value("meme-opinion"))
                .andExpect(jsonPath("$.content[0].targetName").value("단어"))
                .andExpect(jsonPath("$.content[0].openable").value(true))
                .andExpect(jsonPath("$.size").value(10));
    }

    @Test
    @DisplayName("활동 목록의 kind가 없거나 page·size가 범위를 벗어나면 400이고 서비스를 부르지 않는다")
    void 잘못된_활동_요청() throws Exception {
        String path = "/api/admin/members/3/activities";
        mockMvc.perform(get(path).with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get(path).param("kind", "meme-opinion").param("page", "-1").with(ADMIN))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(path).param("kind", "meme-opinion").param("page", "1000001").with(ADMIN))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(path).param("kind", "meme-opinion").param("size", "0").with(ADMIN))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(path).param("kind", "meme-opinion").param("size", "51").with(ADMIN))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(memberService);
    }

    @Test
    @DisplayName("로그인하지 않으면 401, 관리자가 아니면 403이고 서비스를 부르지 않는다")
    void 관리자만() throws Exception {
        RequestPostProcessor member = user("member").roles("USER");
        for (String path : new String[] {"/api/admin/members", "/api/admin/members/stats",
                "/api/admin/members/3/sanctions", "/api/admin/members/3/accuses",
                "/api/admin/members/3/activities/counts", "/api/admin/members/3/activities"}) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(member)).andExpect(status().isForbidden());
        }
        for (MockHttpServletRequestBuilder request : List.of(
                sanction("{\"period\":\"7d\",\"reason\":\"abuse\"}"), release("{\"type\":\"early\"}"))) {
            mockMvc.perform(request).andExpect(status().isUnauthorized());
            mockMvc.perform(request.with(member)).andExpect(status().isForbidden());
        }

        verifyNoInteractions(memberService);
    }
}
