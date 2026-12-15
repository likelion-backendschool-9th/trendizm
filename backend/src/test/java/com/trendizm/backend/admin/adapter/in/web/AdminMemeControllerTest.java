package com.trendizm.backend.admin.adapter.in.web;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.admin.application.dto.AdminMemeResponse;
import com.trendizm.backend.admin.application.dto.AdminMemeThumbnailResponse;
import com.trendizm.backend.admin.application.dto.AdminMemesResponse;
import com.trendizm.backend.admin.application.port.AdminMemeService;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.admin.application.dto.AdminMemesStatsResponse;
import com.trendizm.backend.admin.application.dto.AdminMemeSummaryResponse;
import com.trendizm.backend.aianalysis.application.dto.AdminMemesAiBackfillResponse;
import com.trendizm.backend.auth.adapter.out.security.CustomUserDetails;
import com.trendizm.backend.admin.application.dto.AdminMemeThumbnailRefreshResponse;
import com.trendizm.backend.lookup.application.dto.AdminMemeInterpretationsResponse;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(AdminMemeController.class)
@Import(SecurityConfig.class)
class AdminMemeControllerTest {

    private static final RequestPostProcessor ADMIN = SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN");
    /** id가 필요한 요청(AI 표시 지우기)용 관리자 */
    private static final RequestPostProcessor ADMIN_7 = SecurityMockMvcRequestPostProcessors.user(
            new CustomUserDetails(7L, "admin@test.com", "encoded", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminMemeService memeService;

    @Test
    @DisplayName("문서 목록: status·page·size 기본값은 all, 0, 20이고 q는 없어도 된다. AI 표시가 있으면 ai로 준다")
    void 목록() throws Exception {
        AdminMemesResponse meme = new AdminMemesResponse(3L, "억까", null, "https://example.com/post/001", null, "hidden", 2, null,
                new AdminMemesResponse.AiFlag("hate", "혐오·비하", "특정 집단을 비하하는 설명"));
        AdminMemesResponse plain = new AdminMemesResponse(4L, "럭키비키", null, "https://example.com/post/002", null, "public", 1,
                null, null);
        when(memeService.getMemes("all", null, 0, 20))
                .thenReturn(new PageResponse<>(List.of(meme, plain), 0, 20, 2, 1, false));

        mockMvc.perform(get("/api/admin/memes").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].word").value("억까"))
                .andExpect(jsonPath("$.content[0].status").value("hidden"))
                .andExpect(jsonPath("$.content[0].interpretationCount").value(2))
                .andExpect(jsonPath("$.content[0].ai.reason").value("hate"))
                .andExpect(jsonPath("$.content[0].ai.reasonLabel").value("혐오·비하"))
                .andExpect(jsonPath("$.content[1].ai").doesNotExist())
                .andExpect(jsonPath("$.totalElements").value(2));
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
        when(memeService.getStats()).thenReturn(new AdminMemesStatsResponse(412, 405, 7, 3));

        mockMvc.perform(get("/api/admin/memes/stats").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(412))
                .andExpect(jsonPath("$.visible").value(405))
                .andExpect(jsonPath("$.hidden").value(7))
                .andExpect(jsonPath("$.aiToCheck").value(3));
    }

    @Test
    @DisplayName("AI 표시 지우기는 로그인한 관리자 id와 함께 넘기고 204")
    void AI_표시_지우기() throws Exception {
        mockMvc.perform(put("/api/admin/memes/3/ai-check").with(ADMIN_7))
                .andExpect(status().isNoContent());

        verify(memeService).checkAi(3L, 7L);
    }

    @Test
    @DisplayName("AI 검토 채우기: limit 기본 100, 1~100 밖이면 400")
    void AI_채우기() throws Exception {
        when(memeService.backfillAi(10L, 100)).thenReturn(new AdminMemesAiBackfillResponse(42, 152L));

        mockMvc.perform(post("/api/admin/memes/ai-backfill").param("afterId", "10").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.queued").value(42))
                .andExpect(jsonPath("$.nextAfterId").value(152));
        mockMvc.perform(post("/api/admin/memes/ai-backfill").param("limit", "101").with(ADMIN))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/memes/ai-backfill").param("limit", "0").with(ADMIN))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("로그인하지 않으면 401, 관리자가 아니면 403이고 서비스를 부르지 않는다")
    void 관리자만() throws Exception {
        for (String path : new String[] {"/api/admin/memes", "/api/admin/memes/stats", "/api/admin/memes/3/interpretations"}) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(path).with(user("member").roles("USER"))).andExpect(status().isForbidden());
        }

        mockMvc.perform(patch("/api/admin/memes/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"제목\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/admin/memes/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"제목\"}")
                        .with(user("member").roles("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/admin/memes/3/thumbnail")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/admin/memes/3/thumbnail").with(user("member").roles("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/memes/3/thumbnail/refresh")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/memes/3/thumbnail/refresh").with(user("member").roles("USER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(memeService);
    }

    @Test
    @DisplayName("문서 의견은 숨긴 의견과 aiReviewed를 그대로 준다")
    void 문서_의견() throws Exception {
        when(memeService.getInterpretations(3L)).thenReturn(List.of(
                new AdminMemeInterpretationsResponse(9L, "높은 뜻", "높은 내용", "다른작성", 5, 0, "public",
                        LocalDateTime.of(2026, 1, 2, 3, 4), true),
                new AdminMemeInterpretationsResponse(8L, "숨긴 뜻", "숨긴 내용", "의견작성", 9, 0, "hidden",
                        LocalDateTime.of(2026, 1, 1, 0, 0), false)));

        mockMvc.perform(get("/api/admin/memes/3/interpretations").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].meaning").value("높은 뜻"))
                .andExpect(jsonPath("$[0].aiReviewed").value(true))
                .andExpect(jsonPath("$[0].status").value("public"))
                .andExpect(jsonPath("$[1].status").value("hidden"))
                .andExpect(jsonPath("$[1].aiReviewed").value(false))
                .andExpect(jsonPath("$[1].authorNickname").value("의견작성"));
        verify(memeService).getInterpretations(3L);
    }

    @Test
    @DisplayName("출처 제목은 받은 글 그대로 서비스에 넘기고 바뀐 줄을 준다. 비우면 제목 없음")
    void 제목_변경() throws Exception {
        when(memeService.changeTitle(3L, "  새 제목  ")).thenReturn(
                new AdminMemeResponse(3L, "억까", "새 제목", "https://example.com/post/001", null, "hidden", 2, null, null));
        when(memeService.changeTitle(3L, "   ")).thenReturn(
                new AdminMemeResponse(3L, "억까", null, "https://example.com/post/001", null, "hidden", 2, null, null));

        mockMvc.perform(patch("/api/admin/memes/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"  새 제목  \"}")
                        .with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.word").value("억까"))
                .andExpect(jsonPath("$.title").value("새 제목"))
                .andExpect(jsonPath("$.sourceUrl").value("https://example.com/post/001"));
        mockMvc.perform(patch("/api/admin/memes/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"   \"}")
                        .with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value(nullValue()));
    }

    @Test
    @DisplayName("출처 제목이 256자이거나 제어 문자가 있으면 400이고 서비스를 부르지 않는다")
    void 제목_검증() throws Exception {
        mockMvc.perform(patch("/api/admin/memes/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + "가".repeat(256) + "\"}")
                        .with(ADMIN))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/admin/memes/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"제\\u0000목\"}")
                        .with(ADMIN))
                .andExpect(status().isBadRequest());
        // title이 빠진 본문은 제목을 지우지 않고 막는다(지울 때는 빈 문자열을 보낸다)
        mockMvc.perform(patch("/api/admin/memes/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .with(ADMIN))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(memeService);
    }

    @Test
    @DisplayName("썸네일 지우기와 다시 받기 결과를 준다. 못 받으면 found는 false")
    void 썸네일() throws Exception {
        AdminMemeSummaryResponse row = new AdminMemeSummaryResponse(3L, "억까", null, "https://example.com/post/001", "t.jpg", "public", 0, null, null);
        when(memeService.removeThumbnail(3L)).thenReturn(
                new AdminMemeThumbnailResponse(3L, "억까", null, "https://example.com/post/001", "t.jpg", "public", 0, null, null));
        when(memeService.refreshThumbnail(3L)).thenReturn(new AdminMemeThumbnailRefreshResponse(false, row));

        mockMvc.perform(delete("/api/admin/memes/3/thumbnail").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.word").value("억까"));
        mockMvc.perform(post("/api/admin/memes/3/thumbnail/refresh").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.found").value(false))
                .andExpect(jsonPath("$.meme.word").value("억까"))
                .andExpect(jsonPath("$.meme.sourceUrl").value("https://example.com/post/001"))
                .andExpect(jsonPath("$.meme.thumbnail").value("t.jpg"));
    }
}
