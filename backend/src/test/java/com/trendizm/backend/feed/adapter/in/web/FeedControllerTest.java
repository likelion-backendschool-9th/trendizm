package com.trendizm.backend.feed.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.auth.adapter.out.security.CustomUserDetails;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.feed.application.dto.FeedsCategoriesResponse;
import com.trendizm.backend.feed.application.dto.FeedsResponse;
import com.trendizm.backend.feed.application.port.FeedClickService;
import com.trendizm.backend.feed.application.port.FeedService;
import com.trendizm.backend.feed.application.port.FeedType;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** 피드 목록의 type 파라미터(GET /api/feeds?type=long|short)와 플랫폼 목록(GET /api/feeds/categories) */
@WebMvcTest(FeedController.class)
@Import(SecurityConfig.class)
class FeedControllerTest {

    private static final CustomUserDetails LOGIN_USER = new CustomUserDetails(7L, "member@test.com", "encoded", List.of());

    @Autowired private MockMvc mockMvc;

    @MockitoBean private FeedService feedService;
    @MockitoBean private FeedClickService feedClickService;

    @BeforeEach
    void setUp() {
        given(feedService.getFeeds(any(), any(), any(), anyInt())).willReturn(new FeedsResponse(List.of(), null));
    }

    @Test
    @DisplayName("플랫폼 목록은 로그인 없이 부르고 slug·label 목록을 그대로 준다")
    void 플랫폼_목록() throws Exception {
        given(feedService.getCategories()).willReturn(List.of(new FeedsCategoriesResponse("youtube", "YouTube")));

        mockMvc.perform(get("/api/feeds/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].slug").value("youtube"))
                .andExpect(jsonPath("$[0].label").value("YouTube"));
    }

    @Test
    @DisplayName("type은 long·short(앞뒤 공백 무시)를 받고, 없으면 null(롱폼·숏폼 모두)로 넘긴다")
    void 형식() throws Exception {
        mockMvc.perform(get("/api/feeds").param("type", "long")).andExpect(status().isOk());
        verify(feedService).getFeeds(null, FeedType.LONG, null, 20);

        mockMvc.perform(get("/api/feeds").param("type", " short ").param("size", "10").with(user(LOGIN_USER)))
                .andExpect(status().isOk());
        verify(feedService).getFeeds(7L, FeedType.SHORT, null, 10);

        mockMvc.perform(get("/api/feeds")).andExpect(status().isOk());
        verify(feedService).getFeeds(null, null, null, 20);
    }

    @Test
    @DisplayName("type이 long·short가 아니면(대문자, 빈 값 포함) 400 FEED_INVALID_TYPE이고 목록을 부르지 않는다")
    void 형식_오류() throws Exception {
        for (String type : List.of("LONG", "all", "")) {
            mockMvc.perform(get("/api/feeds").param("type", type))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("FEED_INVALID_TYPE"));
        }
        verifyNoInteractions(feedService);
    }

    @Test
    @DisplayName("cluster를 넘기면 클러스터로 거른 목록을 부른다. 같은 id는 한 번만 넘기고, 없으면 원래 목록이다")
    void 클러스터() throws Exception {
        given(feedService.getClusterFeeds(any(), any(), any(), any(), anyInt()))
                .willReturn(new FeedsResponse(List.of(), null));

        mockMvc.perform(get("/api/feeds").param("type", "short").param("cluster", "3", "1", "3").param("cursor", "p-.o-")
                        .with(user(LOGIN_USER)))
                .andExpect(status().isOk());
        verify(feedService).getClusterFeeds(7L, FeedType.SHORT, new LinkedHashSet<>(List.of(3L, 1L)), "p-.o-", 20);
        verify(feedService, never()).getFeeds(any(), any(), any(), anyInt());
    }

    @Test
    @DisplayName("cluster가 1보다 작거나 숫자가 아니거나 30개를 넘으면 400이고 목록을 부르지 않는다")
    void 클러스터_오류() throws Exception {
        String[] tooMany = IntStream.rangeClosed(1, 31).mapToObj(String::valueOf).toArray(String[]::new);
        for (String[] clusters : List.of(new String[] {"0"}, new String[] {"abc"}, tooMany)) {
            mockMvc.perform(get("/api/feeds").param("cluster", clusters)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(feedService);
    }
}
