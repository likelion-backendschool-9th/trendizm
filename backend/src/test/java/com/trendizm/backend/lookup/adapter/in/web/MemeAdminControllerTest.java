package com.trendizm.backend.lookup.adapter.in.web;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.accuse.application.dto.AccuseDetailResponse;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.MemeAccuseSummary;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import java.util.List;
import java.util.Map;
import com.trendizm.backend.lookup.application.dto.MemeEmbeddingBackfillResult;
import com.trendizm.backend.lookup.application.port.MemeEmbeddingService;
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
import static org.mockito.Mockito.doThrow;

@WebMvcTest(MemeAdminController.class)
@Import(SecurityConfig.class)
class MemeAdminControllerTest {

    private static final RequestPostProcessor ADMIN = SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MemeModerationService moderationService;

    @MockitoBean
    private MemeEmbeddingService embeddingService;

    @Test
    @DisplayName("관리자는 댓글을 지울 수 있다 (204)")
    void 댓글_삭제() throws Exception {
        mockMvc.perform(delete("/api/admin/lookup/comments/{id}", 9L).with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"hate\"}"))
                .andExpect(status().isNoContent());

        verify(moderationService).deleteComment(9L, "hate");
    }

    @Test
    @DisplayName("관리자는 의견을 숨기거나 숨김을 풀 수 있다 (204)")
    void 의견_숨김() throws Exception {
        mockMvc.perform(visibility(5L, "{\"hidden\":true,\"reason\":\"hate\"}").with(ADMIN)).andExpect(status().isNoContent());
        mockMvc.perform(visibility(5L, "{\"hidden\":false}").with(ADMIN)).andExpect(status().isNoContent());

        verify(moderationService).changeInterpretationVisibility(5L, true, "hate");
        verify(moderationService).changeInterpretationVisibility(5L, false, null);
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
    @DisplayName("관리자는 단어 경고를 걸고 풀 수 있다 (204). 단어·상태는 본문으로 받는다")
    void 단어_경고() throws Exception {
        mockMvc.perform(put("/api/admin/lookup/words/status").with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"word\":\"알잘딱/깔센?\",\"status\":\"warned\"}"))
                .andExpect(status().isNoContent());

        verify(moderationService).changeWordStatus("알잘딱/깔센?", "warned");
    }

    @Test
    @DisplayName("단어 경고에 단어·상태가 없거나 단어에 제어 문자가 있으면 400 INVALID_INPUT")
    void 단어_경고_잘못된_요청() throws Exception {
        for (String body : new String[] {"{\"status\":\"warned\"}", "{\"word\":\"tmi\"}",
                "{\"word\":\"t\\u0000mi\",\"status\":\"warned\"}"}) {
            mockMvc.perform(put("/api/admin/lookup/words/status").with(ADMIN)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        verifyNoInteractions(moderationService);
    }

    @Test
    @DisplayName("관리자는 문서를 숨기거나 숨김을 풀 수 있다 (204)")
    void 문서_숨김() throws Exception {
        mockMvc.perform(put("/api/admin/lookup/memes/{id}/visibility", 3L).with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"hidden\":true,\"reason\":\"hate\"}"))
                .andExpect(status().isNoContent());

        verify(moderationService).changeMemeVisibility(3L, true, "hate");
    }

    @Test
    @DisplayName("단어 경고·문서 숨김도 관리자가 아니면 403이다")
    void 경고_숨김_관리자만() throws Exception {
        mockMvc.perform(put("/api/admin/lookup/words/status").with(user("member").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"word\":\"tmi\",\"status\":\"warned\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/lookup/memes/{id}/visibility", 3L)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"hidden\":true,\"reason\":\"hate\"}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(moderationService);
    }

    @Test
    @DisplayName("로그인하지 않으면 401, 관리자가 아니면 403이고 서비스를 부르지 않는다")
    void 관리자만() throws Exception {
        mockMvc.perform(delete("/api/admin/lookup/comments/{id}", 9L)).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/admin/lookup/comments/{id}", 9L).with(user("member").roles("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(visibility(5L, "{\"hidden\":true,\"reason\":\"hate\"}")).andExpect(status().isUnauthorized());
        mockMvc.perform(visibility(5L, "{\"hidden\":true,\"reason\":\"hate\"}").with(user("member").roles("USER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(moderationService);
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder visibility(
            Long id, String body) {
        return put("/api/admin/lookup/interpretations/{id}/visibility", id)
                .contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    @DisplayName("관리자는 신고 목록을 볼 수 있다. type·page·size를 그대로 넘기고 기본은 0, 20이다")
    void 신고_목록() throws Exception {
        MemeAccuseSummary summary = new MemeAccuseSummary("memes", 3L, 2, Map.of("hate", 2L), null, 1L, 3L, "tmi",
                "https://youtu.be/tmi01", "TMI 뜻", "warned");
        when(moderationService.getAccusedTargets("memes", 0, 20))
                .thenReturn(new PageResponse<>(List.of(summary), 0, 20, 1, 1, false));

        mockMvc.perform(get("/api/admin/lookup/accuses").param("type", "memes").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].targetId").value(3))
                .andExpect(jsonPath("$.content[0].reasonCounts.hate").value(2))
                .andExpect(jsonPath("$.content[0].status").value("warned"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("신고 목록에 type이 없거나 page·size가 범위를 벗어나면 400이고 서비스를 부르지 않는다")
    void 신고_목록_잘못된_요청() throws Exception {
        mockMvc.perform(get("/api/admin/lookup/accuses").with(ADMIN)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/lookup/accuses").param("type", "memes").param("size", "101").with(ADMIN))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/lookup/accuses").param("type", "memes").param("page", "-1").with(ADMIN))
                .andExpect(status().isBadRequest());

        verify(moderationService, never()).getAccusedTargets(anyString(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("잘못된 type은 서비스의 MEME_INVALID_ACCUSE_TYPE이 400으로 나간다")
    void 신고_목록_잘못된_종류() throws Exception {
        when(moderationService.getAccusedTargets("items", 0, 20))
                .thenThrow(new BusinessException(MemeErrorCode.MEME_INVALID_ACCUSE_TYPE));

        mockMvc.perform(get("/api/admin/lookup/accuses").param("type", "items").with(ADMIN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEME_INVALID_ACCUSE_TYPE"));
    }

    @Test
    @DisplayName("관리자는 대상 하나의 신고를 신고한 회원 id와 함께 볼 수 있다")
    void 신고_상세() throws Exception {
        when(moderationService.getOpenAccuses("comments", 9L))
                .thenReturn(List.of(new AccuseDetailResponse(1L, 7L, "hate", null, null)));

        mockMvc.perform(get("/api/admin/lookup/accuses/{type}/{id}", "comments", 9L).with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userId").value(7))
                .andExpect(jsonPath("$[0].reason").value("hate"));
    }

    @Test
    @DisplayName("관리자는 신고를 기각할 수 있다 (204). 대기 신고가 없으면 404")
    void 신고_기각() throws Exception {
        mockMvc.perform(post("/api/admin/lookup/accuses/{type}/{id}/dismiss", "memes", 3L).with(ADMIN))
                .andExpect(status().isNoContent());
        verify(moderationService).dismissAccuses("memes", 3L);

        doThrow(new BusinessException(MemeErrorCode.MEME_ACCUSE_NOT_FOUND))
                .when(moderationService).dismissAccuses("memes", 4L);
        mockMvc.perform(post("/api/admin/lookup/accuses/{type}/{id}/dismiss", "memes", 4L).with(ADMIN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEME_ACCUSE_NOT_FOUND"));
    }

    @Test
    @DisplayName("신고 목록·상세·기각도 로그인하지 않으면 401, 관리자가 아니면 403이다")
    void 신고_관리자만() throws Exception {
        mockMvc.perform(get("/api/admin/lookup/accuses").param("type", "memes")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/lookup/accuses/{type}/{id}", "memes", 3L).with(user("member").roles("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/lookup/accuses/{type}/{id}/dismiss", "memes", 3L)
                        .with(user("member").roles("USER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(moderationService);
    }

    @Test
    @DisplayName("댓글 삭제에 사유가 없으면 400이고 서비스를 부르지 않는다")
    void 댓글_삭제_사유_없음() throws Exception {
        mockMvc.perform(delete("/api/admin/lookup/comments/{id}", 9L).with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mockMvc.perform(delete("/api/admin/lookup/comments/{id}", 9L).with(ADMIN))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(moderationService);
    }

    @Test
    @DisplayName("숨길 때 사유가 잘못되면 서비스의 MEME_INVALID_MODERATION_REASON이 400으로 나간다")
    void 숨김_잘못된_사유() throws Exception {
        doThrow(new BusinessException(MemeErrorCode.MEME_INVALID_MODERATION_REASON))
                .when(moderationService).changeMemeVisibility(3L, true, null);

        mockMvc.perform(put("/api/admin/lookup/memes/{id}/visibility", 3L).with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"hidden\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEME_INVALID_MODERATION_REASON"));
    }

    @Test
    @DisplayName("관리자는 기존 문서 임베딩을 채울 수 있다. afterId·limit 기본값은 0, 50이고 다음 시작점을 돌려준다")
    void 임베딩_채우기() throws Exception {
        when(embeddingService.backfill(0L, 50)).thenReturn(new MemeEmbeddingBackfillResult(50, 120L));
        when(embeddingService.backfill(120L, 100)).thenReturn(new MemeEmbeddingBackfillResult(3, null));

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
