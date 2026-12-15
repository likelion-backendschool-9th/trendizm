package com.trendizm.backend.activity.adapter.in.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.activity.application.dto.ActivityPopularSearchesResponse;
import com.trendizm.backend.activity.application.port.ActivityService;
import com.trendizm.backend.auth.adapter.out.security.CustomUserDetails;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.lookup.application.dto.ActivityMeRecentMemesResponse;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest({PopularSearchController.class, MyActivityController.class})
@Import(SecurityConfig.class)
class ActivityControllerTest {

    private static final RequestPostProcessor MEMBER = SecurityMockMvcRequestPostProcessors.user(
            new CustomUserDetails(3L, "me@test.com", "encoded", List.of(new SimpleGrantedAuthority("ROLE_USER"))));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ActivityService activityService;

    @Test
    @DisplayName("인기 검색어는 로그인 없이 볼 수 있다")
    void 인기_검색어() throws Exception {
        when(activityService.getPopularSearches()).thenReturn(List.of(new ActivityPopularSearchesResponse(1, "럭키비키", 2, false)));

        mockMvc.perform(get("/api/activity/popular-searches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].keyword").value("럭키비키"))
                .andExpect(jsonPath("$[0].change").value(2))
                .andExpect(jsonPath("$[0].newEntry").value(false));
    }

    @Test
    @DisplayName("최근 본 밈: 로그인 회원의 목록(기본 5개). 로그인하지 않으면 401, size가 1~20을 벗어나면 400")
    void 최근_본_밈() throws Exception {
        when(activityService.getRecentMemes(3L, 5)).thenReturn(List.of(new ActivityMeRecentMemesResponse(7L, "럭키비키", "제목", null, false)));

        mockMvc.perform(get("/api/activity/me/recent-memes").with(MEMBER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].word").value("럭키비키"));
        mockMvc.perform(get("/api/activity/me/recent-memes").with(MEMBER).param("size", "0")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/activity/me/recent-memes").with(MEMBER).param("size", "21")).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("최근 본 밈은 로그인하지 않으면 401이고 서비스를 부르지 않는다")
    void 로그인_필요() throws Exception {
        mockMvc.perform(get("/api/activity/me/recent-memes")).andExpect(status().isUnauthorized());
        verifyNoInteractions(activityService);
    }
}
