package com.trendizm.backend.admin.adapter.in.web;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.admin.application.port.AdminFeedService;
import com.trendizm.backend.auth.adapter.out.security.CustomUserDetails;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.feed.application.dto.AdminFeedVisibilityResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsStatsResponse;
import com.trendizm.backend.global.response.PageResponse;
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

@WebMvcTest(AdminFeedController.class)
@Import(SecurityConfig.class)
class AdminFeedControllerTest {

    private static final RequestPostProcessor ADMIN = user(new CustomUserDetails(
            7L, "admin@test.com", "encoded", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));

    private static final RequestPostProcessor MEMBER = user(new CustomUserDetails(
            8L, "user@test.com", "encoded", List.of(new SimpleGrantedAuthority("ROLE_USER"))));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminFeedService feedService;

    @Test
    @DisplayName("목록 기본값은 전체·0쪽·20개이고 형식·플랫폼·검색어는 없어도 된다")
    void 목록() throws Exception {
        when(feedService.getFeeds("all", null, null, null, "collected", 0, 20)).thenReturn(page());

        mockMvc.perform(get("/api/admin/feeds").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("예시"))
                .andExpect(jsonPath("$.content[0].format").value("short"))
                .andExpect(jsonPath("$.content[0].hidden").value(false))
                .andExpect(jsonPath("$.totalElements").value(1));

        verify(feedService).getFeeds("all", null, null, null, "collected", 0, 20);
    }

    @Test
    @DisplayName("필터와 검색어와 정렬을 그대로 넘긴다")
    void 필터() throws Exception {
        when(feedService.getFeeds("hidden", "short", "youtube", "밈", "published", 1, 10)).thenReturn(page());

        mockMvc.perform(get("/api/admin/feeds")
                        .param("status", "hidden")
                        .param("format", "short")
                        .param("platform", "youtube")
                        .param("sort", "published")
                        .param("q", "밈")
                        .param("page", "1")
                        .param("size", "10")
                        .with(ADMIN))
                .andExpect(status().isOk());

        verify(feedService).getFeeds("hidden", "short", "youtube", "밈", "published", 1, 10);
    }

    @Test
    @DisplayName("page·size가 범위를 벗어나거나 검색어가 101자·제어 문자면 400이고 서비스를 부르지 않는다")
    void 잘못된_목록_요청() throws Exception {
        mockMvc.perform(get("/api/admin/feeds").param("page", "-1").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/feeds").param("page", "1000001").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/feeds").param("size", "0").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/feeds").param("size", "101").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/feeds").param("q", "a".repeat(101)).with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/feeds").param("q", "a\u0000b").with(ADMIN)).andExpect(status().isBadRequest());

        verifyNoInteractions(feedService);
    }

    @Test
    @DisplayName("현황 숫자를 준다")
    void 현황() throws Exception {
        when(feedService.getStats()).thenReturn(new AdminFeedsStatsResponse(4, 3, 1));

        mockMvc.perform(get("/api/admin/feeds/stats").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.visible").value(3))
                .andExpect(jsonPath("$.hidden").value(1));
    }

    @Test
    @DisplayName("숨김 요청은 피드 id와 hidden을 넘긴다. hidden이 없으면 400")
    void 숨기기() throws Exception {
        when(feedService.changeVisibility(3L, true)).thenReturn(visibility(true));

        mockMvc.perform(put("/api/admin/feeds/3/visibility")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hidden\":true}")
                        .with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.hidden").value(true));

        mockMvc.perform(put("/api/admin/feeds/3/visibility")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .with(ADMIN))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("로그인하지 않으면 401, 관리자가 아니면 403")
    void 권한() throws Exception {
        mockMvc.perform(get("/api/admin/feeds")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/feeds/stats")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/admin/feeds/3/visibility")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hidden\":true}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/feeds").with(MEMBER)).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/feeds/3/visibility")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hidden\":true}")
                        .with(MEMBER))
                .andExpect(status().isForbidden());

        verifyNoInteractions(feedService);
    }

    private static PageResponse<AdminFeedsResponse> page() {
        return new PageResponse<>(List.of(summary(false)), 0, 20, 1, 1, false);
    }

    private static AdminFeedsResponse summary(boolean hidden) {
        return new AdminFeedsResponse(3L, "youtube", "abc", "short", "예시", "채널", null,
                "https://www.youtube.com/shorts/abc", 10L, 15, LocalDateTime.of(2026, 12, 1, 9, 0), hidden, List.of());
    }

    private static AdminFeedVisibilityResponse visibility(boolean hidden) {
        return new AdminFeedVisibilityResponse(3L, "youtube", "abc", "short", "예시", "채널", null,
                "https://www.youtube.com/shorts/abc", 10L, 15, LocalDateTime.of(2026, 12, 1, 9, 0), hidden, List.of());
    }
}
