package com.trendizm.backend.mypage.adapter.in.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.auth.adapter.out.security.CustomUserDetails;
import com.trendizm.backend.auth.adapter.out.security.SecurityConfig;
import com.trendizm.backend.mypage.application.dto.MypageResponse;
import com.trendizm.backend.mypage.application.port.MypageService;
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

@WebMvcTest(MypageController.class)
@Import(SecurityConfig.class)
class MypageControllerTest {

    private static final RequestPostProcessor MEMBER = SecurityMockMvcRequestPostProcessors.user(
            new CustomUserDetails(3L, "me@test.com", "encoded", List.of(new SimpleGrantedAuthority("ROLE_USER"))));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MypageService mypageService;

    @Test
    @DisplayName("로그인한 회원의 활동 요약(보유 포인트, 작성한 댓글 수)을 준다")
    void 요약() throws Exception {
        when(mypageService.getSummary(3L)).thenReturn(new MypageResponse(1200, 8));

        mockMvc.perform(get("/api/mypage").with(MEMBER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pointBalance").value(1200))
                .andExpect(jsonPath("$.commentCount").value(8));
    }

    @Test
    @DisplayName("로그인하지 않으면 401이고 서비스를 부르지 않는다")
    void 로그인_필요() throws Exception {
        mockMvc.perform(get("/api/mypage")).andExpect(status().isUnauthorized());

        verifyNoInteractions(mypageService);
    }
}
