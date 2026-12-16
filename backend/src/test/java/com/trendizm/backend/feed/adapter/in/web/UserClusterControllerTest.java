package com.trendizm.backend.feed.adapter.in.web;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.auth.adapter.out.security.CustomUserDetails;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.feed.application.dto.FeedsClustersMeResponse;
import com.trendizm.backend.feed.application.dto.FeedsClustersPreviewResponse;
import com.trendizm.backend.feed.application.dto.FeedsClustersResponse;
import com.trendizm.backend.feed.application.port.UserClusterService;
import com.trendizm.backend.global.response.PageResponse;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 회원 클러스터 검색(GET /api/feeds/clusters), 키워드 목록(GET /api/feeds/clusters/preview),
 * 내 클러스터 조회·설정(GET·PUT /api/feeds/clusters/me)
 */
@WebMvcTest(UserClusterController.class)
@Import(SecurityConfig.class)
class UserClusterControllerTest {

    private static final CustomUserDetails LOGIN_USER = new CustomUserDetails(7L, "member@test.com", "encoded", List.of());

    @Autowired private MockMvc mockMvc;

    @MockitoBean private UserClusterService userClusterService;

    @Test
    @DisplayName("검색은 q와 page를 넘기고 PageResponse를 그대로 준다")
    void 검색() throws Exception {
        given(userClusterService.searchClusters("캠핑", 1)).willReturn(
                new PageResponse<>(List.of(new FeedsClustersResponse(3L, "캠핑", true)), 1, 50, 51, 2, false));

        mockMvc.perform(get("/api/feeds/clusters").param("q", "캠핑").param("page", "1").with(user(LOGIN_USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(3))
                .andExpect(jsonPath("$.content[0].name").value("캠핑"))
                .andExpect(jsonPath("$.totalElements").value(51));
    }

    @Test
    @DisplayName("검색어가 없거나 비었거나 50자를 넘으면 400 INVALID_INPUT이고 검색하지 않는다")
    void 검색_오류() throws Exception {
        mockMvc.perform(get("/api/feeds/clusters").with(user(LOGIN_USER)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        for (String q : List.of(" ", "가".repeat(51))) {
            mockMvc.perform(get("/api/feeds/clusters").param("q", q).with(user(LOGIN_USER)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        verifyNoInteractions(userClusterService);
    }

    @Test
    @DisplayName("키워드 목록은 로그인 없이도 부르고, 비로그인이면 null, 로그인 회원이면 그 id를 넘긴다")
    void 키워드_목록() throws Exception {
        given(userClusterService.getPreviewClusters(null))
                .willReturn(List.of(new FeedsClustersPreviewResponse(3L, "캠핑", true, null)));
        given(userClusterService.getPreviewClusters(7L))
                .willReturn(List.of(new FeedsClustersPreviewResponse(1L, "축구", false, true)));

        mockMvc.perform(get("/api/feeds/clusters/preview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(3))
                .andExpect(jsonPath("$[0].name").value("캠핑"))
                .andExpect(jsonPath("$[0].mine").value(nullValue()));
        mockMvc.perform(get("/api/feeds/clusters/preview").with(user(LOGIN_USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].name").value("축구"))
                .andExpect(jsonPath("$[0].mine").value(true));
    }

    @Test
    @DisplayName("내 클러스터 조회와 설정은 로그인 회원 id로 부르고, 설정은 보낸 id 목록을 그대로 넘긴다")
    void 조회와_설정() throws Exception {
        given(userClusterService.getMyClusters(7L)).willReturn(List.of(new FeedsClustersMeResponse(1L, "축구", 80)));
        given(userClusterService.replaceMyClusters(7L, List.of(3L, 1L)))
                .willReturn(List.of(new FeedsClustersMeResponse(3L, "캠핑", 100), new FeedsClustersMeResponse(1L, "축구", 80)));

        mockMvc.perform(get("/api/feeds/clusters/me").with(user(LOGIN_USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].name").value("축구"))
                .andExpect(jsonPath("$[0].relevance").value(80));

        mockMvc.perform(put("/api/feeds/clusters/me").with(user(LOGIN_USER)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clusterIds\":[3,1]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(3))
                .andExpect(jsonPath("$[1].id").value(1));
    }

    @Test
    @DisplayName("설정 본문에 clusterIds가 없거나, 빈 id·0 이하 id가 있거나, 200개를 넘으면 400 INVALID_INPUT이고 바꾸지 않는다")
    void 설정_오류() throws Exception {
        String tooMany = LongStream.rangeClosed(1, 201).mapToObj(Long::toString).collect(Collectors.joining(","));
        for (String body : List.of("{}", "{\"clusterIds\":[1,null]}", "{\"clusterIds\":[0]}",
                "{\"clusterIds\":[" + tooMany + "]}")) {
            mockMvc.perform(put("/api/feeds/clusters/me").with(user(LOGIN_USER))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        verifyNoInteractions(userClusterService);
    }
}
