package com.trendizm.backend.member.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.auth.application.port.out.external.TokenProvider;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** 마이페이지 내 정보 조회·수정(3.6·3.7) */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MemberControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private MemberRepository memberRepository;
    @Autowired private TokenProvider tokenProvider;

    private Long memberId;

    @BeforeEach
    void setUp() {
        memberId = memberRepository.save(Member.create("me@test.com", "encoded", "내닉네임", false)).getId();
        memberRepository.save(Member.create("other@test.com", "encoded", "남의닉네임", false));
    }

    private String bearer(Long id) {
        return "Bearer " + tokenProvider.createAccessToken(id, "USER");
    }

    private ResultActions update(String body) throws Exception {
        return mockMvc.perform(patch("/api/members/me")
                .header(HttpHeaders.AUTHORIZATION, bearer(memberId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private Member member() {
        return memberRepository.findById(memberId).orElseThrow();
    }

    @Test
    @DisplayName("내 정보: 이메일·닉네임·가입 시각·수신 설정을 준다 (알림은 기본 켜짐, 마케팅은 가입 때 고른 값)")
    void 조회() throws Exception {
        mockMvc.perform(get("/api/members/me").header(HttpHeaders.AUTHORIZATION, bearer(memberId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("me@test.com"))
                .andExpect(jsonPath("$.nickname").value("내닉네임"))
                .andExpect(jsonPath("$.joinedAt").exists())
                .andExpect(jsonPath("$.notificationEnabled").value(true))
                .andExpect(jsonPath("$.marketingAgreed").value(false));
    }

    @Test
    @DisplayName("닉네임만 보내면 닉네임만 바뀌고 수신 설정은 그대로다")
    void 닉네임_변경() throws Exception {
        update("""
                {"nickname": "새닉네임"}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("새닉네임"))
                .andExpect(jsonPath("$.notificationEnabled").value(true));

        assertThat(member().getNickname()).isEqualTo("새닉네임");
    }

    @Test
    @DisplayName("수신 설정만 보내면 그 항목만 바뀐다")
    void 수신_설정() throws Exception {
        update("""
                {"notificationEnabled": false}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.notificationEnabled").value(false))
                .andExpect(jsonPath("$.marketingAgreed").value(false));
        update("""
                {"marketingAgreed": true}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.notificationEnabled").value(false))
                .andExpect(jsonPath("$.marketingAgreed").value(true));

        assertThat(member().isNotify()).isFalse();
        assertThat(member().isMarketingAgreed()).isTrue();
    }

    @Test
    @DisplayName("다른 회원의 닉네임이면 409 DUPLICATE_NICKNAME, 지금 내 닉네임 그대로면 200")
    void 닉네임_중복() throws Exception {
        update("""
                {"nickname": "남의닉네임"}
                """).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_NICKNAME"));
        update("""
                {"nickname": "내닉네임"}
                """).andExpect(status().isOk());
    }

    @Test
    @DisplayName("닉네임이 1자이거나 공백이 있으면 400 INVALID_INPUT")
    void 닉네임_형식() throws Exception {
        update("""
                {"nickname": "a"}
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        update("""
                {"nickname": "띄어 쓴 닉네임"}
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("전각 공백·한글 채움 문자·폭 없는 공백이 든 닉네임은 400 INVALID_INPUT이고 저장되지 않는다")
    void 보이지_않는_닉네임() throws Exception {
        for (String nickname : new String[] {"\\u3000\\u3000", "\\u3164\\u3164", "닉\\u200B네임", "닉\\u00A0네임"}) {
            update("""
                    {"nickname": "%s"}
                    """.formatted(nickname)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                    .andExpect(jsonPath("$.errors[?(@.field == 'nickname')]").exists());
        }
        assertThat(member().getNickname()).isEqualTo("내닉네임");
    }

    @Test
    @DisplayName("탈퇴했거나 없는 회원의 토큰이면 401")
    void 탈퇴_회원() throws Exception {
        member().withdraw();
        mockMvc.perform(get("/api/members/me").header(HttpHeaders.AUTHORIZATION, bearer(memberId)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/members/me").header(HttpHeaders.AUTHORIZATION, bearer(999_999L)))
                .andExpect(status().isUnauthorized());
    }
}
