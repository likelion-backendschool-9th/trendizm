package com.trendizm.backend.lookup.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.LookupMemeResponse;
import com.trendizm.backend.lookup.application.dto.LookupMemesResponse;
import com.trendizm.backend.lookup.application.dto.command.MemeListQuery;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeService;
import com.trendizm.backend.lookup.application.port.MemeSite;
import com.trendizm.backend.lookup.application.port.MemeSort;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(MemeController.class)
@Import(SecurityConfig.class)
class MemeControllerTest {

    private static final LookupMemeResponse MEME = new LookupMemeResponse(
            1L, "알잘딱깔센", "https://video.example.com/watch/01", "https://video.example.com/watch/01", null, null, "영상 제목", null, false, false, false,
            LocalDateTime.now());

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MemeService memeService;

    @Test
    @DisplayName("로그인 없이 q로 단어가 같은 문서 목록(출처별)을 조회한다")
    void 단어로_목록() throws Exception {
        given(memeService.getMemesByWord("알잘딱깔센", null, null, 0, 20))
                .willReturn(new PageResponse<>(List.of(LookupMemesResponse.Search.of(MEME)), 0, 20, 1, 1, false));

        mockMvc.perform(get("/api/lookup/memes").param("q", "알잘딱깔센"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].word").value("알잘딱깔센"))
                .andExpect(jsonPath("$.content[0].sourceUrl").value("https://video.example.com/watch/01"))
                .andExpect(jsonPath("$.content[0].sourceSubforumName").value(nullValue()))
                .andExpect(jsonPath("$.content[0].sourceSubforumUrl").value(nullValue()));
    }

    @Test
    @DisplayName("sourceUrl을 함께 주면 서비스에 넘긴다 (인코딩된 ?·&도 주소 안의 값으로 받는다)")
    void 단어와_출처로_목록() throws Exception {
        given(memeService.getMemesByWord("알잘딱깔센", "https://youtube.com/watch?v=abc&t=30s", null, 0, 20))
                .willReturn(new PageResponse<>(List.of(LookupMemesResponse.Search.of(MEME)), 0, 20, 1, 1, false));

        // 브라우저처럼 값을 인코딩해서 보낸다. MockMvc의 문자열 주소는 %를 한 번 더 인코딩하므로 URI로 넘긴다
        String query = "q=" + URLEncoder.encode("알잘딱깔센", StandardCharsets.UTF_8)
                + "&sourceUrl=" + URLEncoder.encode("https://youtube.com/watch?v=abc&t=30s", StandardCharsets.UTF_8);
        mockMvc.perform(get(URI.create("/api/lookup/memes?" + query)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1));
    }

    @Test
    @DisplayName("sourceUrl이 http(s)://가 아니면 400 INVALID_INPUT")
    void 잘못된_출처_주소() throws Exception {
        mockMvc.perform(get("/api/lookup/memes").param("q", "TMI").param("sourceUrl", "javascript:alert(1)"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        verifyNoInteractions(memeService);
    }

    @Test
    @DisplayName("목록에서 고른 문서를 id로 조회한다")
    void 문서_조회() throws Exception {
        given(memeService.getMeme(1L, null)).willReturn(MEME);

        mockMvc.perform(get("/api/lookup/memes/{memeId}", 1L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("영상 제목"))
                .andExpect(jsonPath("$.sourceSubforumName").value(nullValue()))
                .andExpect(jsonPath("$.sourceSubforumUrl").value(nullValue()));
    }

    @Test
    @DisplayName("없는 문서는 404 MEME_NOT_FOUND")
    void 없는_문서() throws Exception {
        given(memeService.getMeme(99L, null)).willThrow(new BusinessException(MemeErrorCode.MEME_NOT_FOUND));

        mockMvc.perform(get("/api/lookup/memes/{memeId}", 99L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEME_NOT_FOUND"));
    }

    @Test
    @DisplayName("'/'나 '%'가 들어간 단어도 q로 조회할 수 있다")
    void 특수문자_단어() throws Exception {
        given(memeService.getMemesByWord("50%/할인", null, null, 0, 20))
                .willReturn(new PageResponse<>(List.of(LookupMemesResponse.Search.of(MEME)), 0, 20, 1, 1, false));

        mockMvc.perform(get("/api/lookup/memes").param("q", "50%/할인"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("q가 비어 있으면 400 INVALID_INPUT")
    void 빈_단어() throws Exception {
        mockMvc.perform(get("/api/lookup/memes").param("q", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        verifyNoInteractions(memeService);
    }

    @Test
    @DisplayName("q나 keyword에 NULL 같은 제어 문자가 있으면 400 INVALID_INPUT")
    void 제어_문자_검색어() throws Exception {
        mockMvc.perform(get("/api/lookup/memes").param("q", "TMI\u0000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mockMvc.perform(get("/api/lookup/memes").param("keyword", "\u0000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        verifyNoInteractions(memeService);
    }

    @Test
    @DisplayName("목록은 keyword와 페이지 값을 서비스에 넘긴다")
    void 목록() throws Exception {
        LookupMemesResponse summary = new LookupMemesResponse(1L, "알잘딱깔센", "https://youtube.com/watch?v=al01", "https://youtube.com/watch?v=al01", null,
                null, null, null, false, LocalDateTime.now(), 3,
                new LookupMemesResponse.TopOpinion(9L, "알아서 잘 딱", "알아서 잘 딱 깔끔하고 센스 있게", List.of("이건 알잘딱깔센으로 해 줘"), "밈장인", 5, 2, LocalDateTime.now()));
        given(memeService.getMemes(new MemeListQuery("알", MemeSite.ALL, MemeSort.LATEST, 1, 10)))
                .willReturn(new PageResponse<>(List.of(summary), 1, 10, 11, 2, false));

        mockMvc.perform(get("/api/lookup/memes").param("keyword", "알").param("page", "1").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].word").value("알잘딱깔센"))
                .andExpect(jsonPath("$.content[0].sourceSubforumName").value(nullValue()))
                .andExpect(jsonPath("$.content[0].sourceSubforumUrl").value(nullValue()))
                .andExpect(jsonPath("$.content[0].opinionCount").value(3))
                .andExpect(jsonPath("$.content[0].topOpinion.commentCount").value(2))
                .andExpect(jsonPath("$.content[0].topOpinion.content").value("알아서 잘 딱 깔끔하고 센스 있게"))
                .andExpect(jsonPath("$.content[0].topOpinion.examples[0]").value("이건 알잘딱깔센으로 해 줘"))
                .andExpect(jsonPath("$.page").value(1));
    }

    @Test
    @DisplayName("목록은 site와 sort를 서비스에 넘기고, 없는 값이면 400")
    void 목록_사이트_정렬() throws Exception {
        given(memeService.getMemes(new MemeListQuery(null, MemeSite.YOUTUBE, MemeSort.OPINIONS, 0, 20)))
                .willReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, false));

        mockMvc.perform(get("/api/lookup/memes").param("site", "youtube").param("sort", "opinions"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/lookup/memes").param("site", "naver"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEME_INVALID_SITE"));
        mockMvc.perform(get("/api/lookup/memes").param("sort", "trust"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEME_INVALID_SORT"));
    }

    @Test
    @DisplayName("page가 너무 크면 500이 아니라 400 INVALID_INPUT")
    void 너무_큰_페이지() throws Exception {
        mockMvc.perform(get("/api/lookup/memes").param("page", "1000001"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mockMvc.perform(get("/api/lookup/memes").param("q", "알잘딱").param("page", "2147483647"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        verifyNoInteractions(memeService);
    }

    @Test
    @DisplayName("size가 100을 넘으면 400 INVALID_INPUT")
    void 잘못된_페이지_크기() throws Exception {
        mockMvc.perform(get("/api/lookup/memes").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        verifyNoInteractions(memeService);
    }

    @Test
    @DisplayName("조회(GET)만 공개다. 로그인 없이 POST하면 401")
    void 조회_외에는_로그인_필요() throws Exception {
        mockMvc.perform(post("/api/lookup/memes"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(memeService);
    }

    @Test
    @DisplayName("검색창 검색(from=search)이고 출처 주소 없이 첫 페이지를 찾았고 결과가 있을 때만 인기 검색어에 넘긴다(사용자 IP 포함)")
    void 검색창_검색만_집계() throws Exception {
        given(memeService.getMemesByWord(anyString(), any(), any(), anyInt(), anyInt()))
                .willReturn(new PageResponse<>(List.of(LookupMemesResponse.Search.of(MEME)), 0, 20, 1, 1, false));
        given(memeService.getMemesByWord(eq("없는말"), any(), any(), anyInt(), anyInt()))
                .willReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, false));

        mockMvc.perform(get("/api/lookup/memes").param("q", "알잘딱깔센").param("from", "search")
                .header("X-Real-IP", "203.0.113.7")).andExpect(status().isOk());
        mockMvc.perform(get("/api/lookup/memes").param("q", "없는말").param("from", "search")).andExpect(status().isOk());
        mockMvc.perform(get("/api/lookup/memes").param("q", "알잘딱깔센")).andExpect(status().isOk());
        mockMvc.perform(get("/api/lookup/memes").param("q", "알잘딱깔센").param("from", "search")
                .param("sourceUrl", "https://youtu.be/abc")).andExpect(status().isOk());
        mockMvc.perform(get("/api/lookup/memes").param("q", "알잘딱깔센").param("from", "search").param("page", "1"))
                .andExpect(status().isOk());

        verify(memeService, times(1)).recordSearch(anyString(), any(), any());
        verify(memeService).recordSearch("알잘딱깔센", null, "203.0.113.7");
    }
}
