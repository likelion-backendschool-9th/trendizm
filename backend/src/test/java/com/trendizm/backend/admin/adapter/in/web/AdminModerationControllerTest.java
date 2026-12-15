package com.trendizm.backend.admin.adapter.in.web;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.admin.application.exception.AdminErrorCode;
import com.trendizm.backend.admin.application.port.AdminModerationService;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.global.error.BusinessException;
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

@WebMvcTest(AdminModerationController.class)
@Import(SecurityConfig.class)
class AdminModerationControllerTest {

    private static final RequestPostProcessor ADMIN = SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminModerationService moderationService;

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, String body) {
        return builder.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    @DisplayName("숨김·숨김 해제는 종류·id·hidden·reason을 그대로 넘긴다 (204)")
    void 숨김() throws Exception {
        mockMvc.perform(json(put("/api/admin/moderation/{type}/{id}/visibility", "memes", 3L),
                        "{\"hidden\":true,\"reason\":\"hate\"}").with(ADMIN))
                .andExpect(status().isNoContent());
        mockMvc.perform(json(put("/api/admin/moderation/{type}/{id}/visibility", "item-questions", 5L),
                        "{\"hidden\":false}").with(ADMIN))
                .andExpect(status().isNoContent());

        verify(moderationService).changeVisibility("memes", 3L, true, "hate");
        verify(moderationService).changeVisibility("item-questions", 5L, false, null);
    }

    @Test
    @DisplayName("hidden이 없으면 400 INVALID_INPUT이고 서비스를 부르지 않는다")
    void 숨김_값_없음() throws Exception {
        mockMvc.perform(json(put("/api/admin/moderation/{type}/{id}/visibility", "memes", 3L), "{}").with(ADMIN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        verifyNoInteractions(moderationService);
    }

    @Test
    @DisplayName("숨김이 없는 종류는 서비스의 ADMIN_ACTION_NOT_SUPPORTED가 400으로 나간다")
    void 숨김_없는_종류() throws Exception {
        doThrow(new BusinessException(AdminErrorCode.ADMIN_ACTION_NOT_SUPPORTED))
                .when(moderationService).changeVisibility("rating-reviews", 1L, true, "hate");

        mockMvc.perform(json(put("/api/admin/moderation/{type}/{id}/visibility", "rating-reviews", 1L),
                        "{\"hidden\":true,\"reason\":\"hate\"}").with(ADMIN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ADMIN_ACTION_NOT_SUPPORTED"));
    }

    @Test
    @DisplayName("경고 걸기·풀기 (204). warned가 없으면 400")
    void 경고() throws Exception {
        mockMvc.perform(json(put("/api/admin/moderation/memes/{id}/warning", 3L), "{\"warned\":true}").with(ADMIN))
                .andExpect(status().isNoContent());
        verify(moderationService).changeWarning(3L, true);

        mockMvc.perform(json(put("/api/admin/moderation/memes/{id}/warning", 3L), "{}").with(ADMIN))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("댓글 삭제 (204). 사유가 없으면 400이고 서비스를 부르지 않는다")
    void 댓글_삭제() throws Exception {
        mockMvc.perform(json(delete("/api/admin/moderation/{type}/{id}", "item-comments", 9L), "{\"reason\":\"ad\"}")
                        .with(ADMIN))
                .andExpect(status().isNoContent());
        verify(moderationService).deleteComment("item-comments", 9L, "ad");

        mockMvc.perform(json(delete("/api/admin/moderation/{type}/{id}", "meme-comments", 9L), "{}").with(ADMIN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("추천 아이템 광고 표시·해제 (204). marked가 없으면 400")
    void 광고_표시() throws Exception {
        mockMvc.perform(json(put("/api/admin/moderation/item-recommendations/{id}/ad", 5L), "{\"marked\":true}")
                        .with(ADMIN))
                .andExpect(status().isNoContent());
        verify(moderationService).changeAdminAd(5L, true);

        mockMvc.perform(json(put("/api/admin/moderation/item-recommendations/{id}/ad", 5L), "{}").with(ADMIN))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("로그인하지 않으면 401, 관리자가 아니면 403이고 서비스를 부르지 않는다")
    void 관리자만() throws Exception {
        mockMvc.perform(json(put("/api/admin/moderation/{type}/{id}/visibility", "memes", 3L),
                        "{\"hidden\":true,\"reason\":\"hate\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(json(put("/api/admin/moderation/memes/{id}/warning", 3L), "{\"warned\":true}")
                        .with(user("member").roles("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(delete("/api/admin/moderation/{type}/{id}", "meme-comments", 9L), "{\"reason\":\"ad\"}")
                        .with(user("member").roles("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(put("/api/admin/moderation/item-recommendations/{id}/ad", 5L), "{\"marked\":true}")
                        .with(user("member").roles("USER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(moderationService);
    }
}
