package com.trendizm.backend.admin.adapter.in.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.admin.application.port.AdminMemeService;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.MemeAdminStats;
import com.trendizm.backend.lookup.application.dto.MemeAdminSummary;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(AdminMemeController.class)
@Import(SecurityConfig.class)
class AdminMemeControllerTest {

    private static final RequestPostProcessor ADMIN = SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminMemeService memeService;

    @Test
    @DisplayName("문서 목록: status·page·size 기본값은 all, 0, 20이고 q는 없어도 된다")
    void 목록() throws Exception {
        MemeAdminSummary meme = new MemeAdminSummary(3L, "억까", null, "https://example.com/post/001", "hidden", 2, null);
        when(memeService.getMemes("all", null, 0, 20)).thenReturn(new PageResponse<>(List.of(meme), 0, 20, 1, 1, false));

        mockMvc.perform(get("/api/admin/memes").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].word").value("억까"))
                .andExpect(jsonPath("$.content[0].status").value("hidden"))
                .andExpect(jsonPath("$.content[0].interpretationCount").value(2))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("page·size가 범위를 벗어나거나, 검색어가 500자를 넘거나 제어 문자가 있으면 400이고 서비스를 부르지 않는다")
    void 잘못된_요청() throws Exception {
        mockMvc.perform(get("/api/admin/memes").param("page", "-1").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/memes").param("page", "1000001").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/memes").param("size", "101").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/memes").param("q", "가".repeat(501)).with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/memes").param("q", "억\u0000까").with(ADMIN)).andExpect(status().isBadRequest());

        verifyNoInteractions(memeService);
    }

    @Test
    @DisplayName("문서 수를 준다")
    void 문서_수() throws Exception {
        when(memeService.getStats()).thenReturn(new MemeAdminStats(412, 405, 7));

        mockMvc.perform(get("/api/admin/memes/stats").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(412))
                .andExpect(jsonPath("$.visible").value(405))
                .andExpect(jsonPath("$.hidden").value(7));
    }

    @Test
    @DisplayName("로그인하지 않으면 401, 관리자가 아니면 403이고 서비스를 부르지 않는다")
    void 관리자만() throws Exception {
        for (String path : new String[] {"/api/admin/memes", "/api/admin/memes/stats"}) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(user("member").roles("USER"))).andExpect(status().isForbidden());
        }

        verifyNoInteractions(memeService);
    }
}
