package com.trendizm.backend.lookup.adapter.in.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.lookup.application.dto.AdminLookupEmbeddingsBackfillResponse;
import com.trendizm.backend.lookup.application.port.MemeEmbeddingService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(MemeAdminController.class)
@Import(SecurityConfig.class)
class MemeAdminControllerTest {

    private static final RequestPostProcessor ADMIN = user("admin").roles("ADMIN");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MemeEmbeddingService embeddingService;

    @Test
    @DisplayName("관리자는 기존 문서 임베딩을 채울 수 있다. afterId·limit 기본값은 0, 50이고 다음 시작점을 돌려준다")
    void 임베딩_채우기() throws Exception {
        when(embeddingService.backfill(0L, 50)).thenReturn(new AdminLookupEmbeddingsBackfillResponse(50, 120L));
        when(embeddingService.backfill(120L, 100)).thenReturn(new AdminLookupEmbeddingsBackfillResponse(3, null));

        mockMvc.perform(post("/api/admin/lookup/embeddings/backfill").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processed").value(50))
                .andExpect(jsonPath("$.nextAfterId").value(120));
        mockMvc.perform(post("/api/admin/lookup/embeddings/backfill").param("afterId", "120").param("limit", "100")
                        .with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nextAfterId").doesNotExist());
    }

    @Test
    @DisplayName("임베딩 채우기의 limit가 1~100을, afterId가 0 이상을 벗어나면 400이고 서비스를 부르지 않는다. 관리자가 아니면 403")
    void 임베딩_채우기_잘못된_요청() throws Exception {
        for (String[] params : new String[][] {{"limit", "0"}, {"limit", "101"}, {"afterId", "-1"}}) {
            mockMvc.perform(post("/api/admin/lookup/embeddings/backfill").param(params[0], params[1]).with(ADMIN))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/admin/lookup/embeddings/backfill").with(user("member").roles("USER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(embeddingService);
    }
}
