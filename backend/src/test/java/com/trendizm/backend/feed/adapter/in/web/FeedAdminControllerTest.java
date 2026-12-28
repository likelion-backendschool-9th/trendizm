package com.trendizm.backend.feed.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.auth.adapter.out.security.CustomUserDetails;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.feed.adapter.out.sse.SseFeedCollectPusher;
import com.trendizm.backend.feed.application.dto.AdminFeedsClustersCloseAllResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsClustersOpenAllResponse;
import com.trendizm.backend.feed.application.port.ClusterService;
import com.trendizm.backend.feed.application.port.FeedCollectService;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(FeedAdminController.class)
@Import(SecurityConfig.class)
class FeedAdminControllerTest {

    private static final RequestPostProcessor ADMIN = user(new CustomUserDetails(
            7L, "admin@test.com", "encoded", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));

    private static final RequestPostProcessor MEMBER = user(new CustomUserDetails(
            8L, "user@test.com", "encoded", List.of(new SimpleGrantedAuthority("ROLE_USER"))));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ClusterService clusterService;

    @MockitoBean
    private FeedCollectService feedCollectService;

    @Test
    @DisplayName("수집 상태는 SSE로 준다. 실행한 적이 없으면 IDLE 상태를 보내고 닫는다. 중간 서버가 모아 두지 않게 하는 헤더를 붙인다")
    void 수집_상태_SSE() throws Exception {
        when(feedCollectService.subscribeCollectStatus())
                .thenAnswer(invocation -> new SseFeedCollectPusher().subscribe());

        MvcResult result = mockMvc.perform(get("/api/admin/feeds/status")
                        .accept(MediaType.TEXT_EVENT_STREAM).with(ADMIN))
                .andExpect(request().asyncStarted())
                .andExpect(header().string("X-Accel-Buffering", "no"))
                .andExpect(header().string("Cache-Control", "no-cache, no-transform"))
                .andReturn();

        // 서버가 연결을 닫을 때까지 기다린다. 이때의 내부 재처리(ASYNC dispatch)는 JWT 없이 오지만 401·403이 나지 않아야 한다
        mockMvc.perform(asyncDispatch(result)).andExpect(status().isOk());
        assertThat(result.getResponse().getContentAsString())
                .startsWith("event:status\ndata:{\"state\":\"IDLE\"")
                .contains("\"stages\":[]");
    }

    @Test
    @DisplayName("수집 상태는 관리자만 받는다")
    void 수집_상태_권한() throws Exception {
        mockMvc.perform(get("/api/admin/feeds/status").accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/feeds/status").accept(MediaType.TEXT_EVENT_STREAM).with(MEMBER))
                .andExpect(status().isForbidden());
        verifyNoInteractions(feedCollectService);
    }

    @Test
    @DisplayName("조건 전체를 공개·비공개로 바꾸면 바뀐 개수를 주고, 필터를 그대로 넘긴다")
    void 조건_전체_변경() throws Exception {
        when(clusterService.openAll(false, "방어", 40L)).thenReturn(new AdminFeedsClustersOpenAllResponse(12));
        when(clusterService.closeAll(null, null, 7L)).thenReturn(new AdminFeedsClustersCloseAllResponse(3));

        mockMvc.perform(post("/api/admin/feeds/clusters/open-all")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"public\":false,\"query\":\"방어\",\"expectedTotal\":40}")
                        .with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.changed").value(12));
        mockMvc.perform(post("/api/admin/feeds/clusters/close-all")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedTotal\":7}")
                        .with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.changed").value(3));

        verify(clusterService).openAll(false, "방어", 40L);
        verify(clusterService).closeAll(null, null, 7L);
    }

    @Test
    @DisplayName("검색어가 51자이거나 제어 문자면 400이고 서비스를 부르지 않는다")
    void 잘못된_검색어() throws Exception {
        mockMvc.perform(post("/api/admin/feeds/clusters/open-all")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedTotal\":1,\"query\":\"" + "가".repeat(51) + "\"}")
                        .with(ADMIN))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/feeds/clusters/close-all")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedTotal\":1,\"query\":\"a\\u0000b\"}")
                        .with(ADMIN))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(clusterService);
    }

    @Test
    @DisplayName("화면에서 본 개수(expectedTotal)가 없거나 음수면 400이고 서비스를 부르지 않는다")
    void 본_개수_없음() throws Exception {
        mockMvc.perform(post("/api/admin/feeds/clusters/open-all")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"public\":false}")
                        .with(ADMIN))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/feeds/clusters/close-all")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedTotal\":-1}")
                        .with(ADMIN))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(clusterService);
    }

    @Test
    @DisplayName("로그인하지 않으면 401, 관리자가 아니면 403")
    void 권한() throws Exception {
        for (String path : List.of("/api/admin/feeds/clusters/open-all", "/api/admin/feeds/clusters/close-all")) {
            mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}").with(MEMBER))
                    .andExpect(status().isForbidden());
        }

        verifyNoInteractions(clusterService);
    }
}
