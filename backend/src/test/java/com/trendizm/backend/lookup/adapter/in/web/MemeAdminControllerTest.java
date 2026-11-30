package com.trendizm.backend.lookup.adapter.in.web;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(MemeAdminController.class)
@Import(SecurityConfig.class)
class MemeAdminControllerTest {

    private static final RequestPostProcessor ADMIN = SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MemeModerationService moderationService;

    @Test
    @DisplayName("관리자는 댓글을 지울 수 있다 (204)")
    void 댓글_삭제() throws Exception {
        mockMvc.perform(delete("/api/admin/lookup/comments/{id}", 9L).with(ADMIN))
                .andExpect(status().isNoContent());

        verify(moderationService).deleteComment(9L);
    }

    @Test
    @DisplayName("관리자는 의견을 숨기거나 숨김을 풀 수 있다 (204)")
    void 의견_숨김() throws Exception {
        mockMvc.perform(visibility(5L, "{\"hidden\":true}").with(ADMIN)).andExpect(status().isNoContent());
        mockMvc.perform(visibility(5L, "{\"hidden\":false}").with(ADMIN)).andExpect(status().isNoContent());

        verify(moderationService).changeInterpretationVisibility(5L, true);
        verify(moderationService).changeInterpretationVisibility(5L, false);
    }

    @Test
    @DisplayName("hidden 값이 없으면 400 INVALID_INPUT")
    void 의견_숨김_값_없음() throws Exception {
        mockMvc.perform(visibility(5L, "{}").with(ADMIN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        verifyNoInteractions(moderationService);
    }

    @Test
    @DisplayName("로그인하지 않으면 401, 관리자가 아니면 403이고 서비스를 부르지 않는다")
    void 관리자만() throws Exception {
        mockMvc.perform(delete("/api/admin/lookup/comments/{id}", 9L)).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/admin/lookup/comments/{id}", 9L).with(user("member").roles("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(visibility(5L, "{\"hidden\":true}")).andExpect(status().isUnauthorized());
        mockMvc.perform(visibility(5L, "{\"hidden\":true}").with(user("member").roles("USER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(moderationService);
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder visibility(
            Long id, String body) {
        return put("/api/admin/lookup/interpretations/{id}/visibility", id)
                .contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
