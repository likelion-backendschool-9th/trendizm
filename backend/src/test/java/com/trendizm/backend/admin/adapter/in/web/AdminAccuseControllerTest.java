package com.trendizm.backend.admin.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.admin.application.dto.AdminAccuseResponse;
import com.trendizm.backend.admin.application.dto.AdminAccusesResponse;
import com.trendizm.backend.admin.application.exception.AdminErrorCode;
import com.trendizm.backend.admin.application.port.AdminAccuseService;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import com.trendizm.backend.accuse.application.dto.AdminAccusesAutoHideResponse;
import org.springframework.http.MediaType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(AdminAccuseController.class)
@Import(SecurityConfig.class)
class AdminAccuseControllerTest {

    private static final RequestPostProcessor ADMIN = SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminAccuseService accuseService;

    @Test
    @DisplayName("신고 내역: types는 쉼표로 여러 개를 받고, status·days·page·size 기본값은 open, 90, 0, 20이다")
    void 신고_내역() throws Exception {
        AdminAccusesResponse card = new AdminAccusesResponse("memes", "밈 문서", 3L, 2, Map.of("hate", 2L), null, null,
                1L, "작성자", "TMI 뜻", null, "public", 3L, "tmi", "https://youtu.be/tmi01", false, false, null, null);
        when(accuseService.getAccuses(List.of("memes", "item-questions"), "open", 90, 0, 20))
                .thenReturn(new PageResponse<>(List.of(card), 0, 20, 1, 1, false));

        mockMvc.perform(get("/api/admin/accuses").param("types", "memes,item-questions").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].type").value("memes"))
                .andExpect(jsonPath("$.content[0].typeLabel").value("밈 문서"))
                .andExpect(jsonPath("$.content[0].reasonCounts.hate").value(2))
                .andExpect(jsonPath("$.content[0].authorNickname").value("작성자"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("types가 없거나 days·page·size가 범위를 벗어나면 400이고 서비스를 부르지 않는다")
    void 신고_내역_잘못된_요청() throws Exception {
        mockMvc.perform(get("/api/admin/accuses").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/accuses").param("types", "memes").param("size", "101").with(ADMIN))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/accuses").param("types", "memes").param("page", "-1").with(ADMIN))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/accuses").param("types", "memes").param("page", "2147483647").with(ADMIN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        for (String days : new String[] {"0", "3651"}) {
            mockMvc.perform(get("/api/admin/accuses").param("types", "memes").param("days", days).with(ADMIN))
                    .andExpect(status().isBadRequest());
        }

        verify(accuseService, never()).getAccuses(any(), anyString(), anyInt(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("잘못된 종류는 서비스의 ADMIN_INVALID_ACCUSE_TYPE이 400으로 나간다")
    void 잘못된_종류() throws Exception {
        when(accuseService.getAccuses(List.of("items"), "open", 90, 0, 20))
                .thenThrow(new BusinessException(AdminErrorCode.ADMIN_INVALID_ACCUSE_TYPE));

        mockMvc.perform(get("/api/admin/accuses").param("types", "items").with(ADMIN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ADMIN_INVALID_ACCUSE_TYPE"));
    }

    @Test
    @DisplayName("신고 내용: 신고자 닉네임과 함께 준다. status 기본값은 open이다")
    void 신고_내용() throws Exception {
        when(accuseService.getAccuseDetails("meme-comments", 9L, "open"))
                .thenReturn(List.of(new AdminAccuseResponse(1L, "hate", null, null, 7L, "신고자", null, null, null)));

        mockMvc.perform(get("/api/admin/accuses/{type}/{id}", "meme-comments", 9L).with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].reporterNickname").value("신고자"))
                .andExpect(jsonPath("$[0].reason").value("hate"));
    }

    @Test
    @DisplayName("기각하면 204, 대기 신고가 없으면 404 ADMIN_ACCUSE_NOT_FOUND")
    void 기각() throws Exception {
        mockMvc.perform(post("/api/admin/accuses/{type}/{id}/dismiss", "memes", 3L).with(ADMIN))
                .andExpect(status().isNoContent());
        verify(accuseService).dismiss("memes", 3L);

        doThrow(new BusinessException(AdminErrorCode.ADMIN_ACCUSE_NOT_FOUND)).when(accuseService).dismiss("memes", 4L);
        mockMvc.perform(post("/api/admin/accuses/{type}/{id}/dismiss", "memes", 4L).with(ADMIN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ADMIN_ACCUSE_NOT_FOUND"));
    }

    @Test
    @DisplayName("로그인하지 않으면 401, 관리자가 아니면 403이고 서비스를 부르지 않는다")
    void 관리자만() throws Exception {
        mockMvc.perform(get("/api/admin/accuses").param("types", "memes")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/accuses").param("types", "memes").with(user("member").roles("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/accuses/{type}/{id}", "memes", 3L).with(user("member").roles("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/accuses/{type}/{id}/dismiss", "memes", 3L).with(user("member").roles("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/accuses/{type}/{id}/confirm-auto-hide", "memes", 3L)
                        .with(user("member").roles("USER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(accuseService);
    }

    @Test
    @DisplayName("자동 숨김 설정: 조회와 변경. 기준이 3~100 밖이거나 값이 없으면 400이고 서비스를 부르지 않는다")
    void 자동_숨김_설정() throws Exception {
        when(accuseService.getAutoHideSetting()).thenReturn(new AdminAccusesAutoHideResponse(false, 10, 3, 100));
        when(accuseService.changeAutoHideSetting(true, 12)).thenReturn(new AdminAccusesAutoHideResponse(true, 12, 3, 100));

        mockMvc.perform(get("/api/admin/accuses/auto-hide").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.autoHideEnabled").value(false))
                .andExpect(jsonPath("$.autoHideThreshold").value(10));
        mockMvc.perform(put("/api/admin/accuses/auto-hide").with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"threshold\":12}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.autoHideEnabled").value(true))
                .andExpect(jsonPath("$.autoHideThreshold").value(12));
        for (String body : new String[] {"{\"enabled\":true,\"threshold\":2}", "{\"enabled\":true,\"threshold\":101}",
                "{\"threshold\":10}"}) {
            mockMvc.perform(put("/api/admin/accuses/auto-hide").with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }
        verify(accuseService, never()).changeAutoHideSetting(true, 2);
    }

    @Test
    @DisplayName("자동 숨김 확정은 204, 자동 숨김 신고가 없으면 404 ADMIN_ACCUSE_NOT_AUTO_HIDDEN")
    void 자동_숨김_확정() throws Exception {
        mockMvc.perform(post("/api/admin/accuses/{type}/{id}/confirm-auto-hide", "memes", 3L).with(ADMIN))
                .andExpect(status().isNoContent());
        verify(accuseService).confirmAutoHide("memes", 3L);

        doThrow(new BusinessException(AdminErrorCode.ADMIN_ACCUSE_NOT_AUTO_HIDDEN))
                .when(accuseService).confirmAutoHide("memes", 4L);
        mockMvc.perform(post("/api/admin/accuses/{type}/{id}/confirm-auto-hide", "memes", 4L).with(ADMIN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ADMIN_ACCUSE_NOT_AUTO_HIDDEN"));
    }
}
