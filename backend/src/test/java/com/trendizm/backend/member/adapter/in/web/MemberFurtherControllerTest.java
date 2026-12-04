package com.trendizm.backend.member.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.auth.application.port.out.TokenProvider;
import com.trendizm.backend.member.application.dto.MemberProfile;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.member.application.port.out.FurtherQuestionOptionRepository;
import com.trendizm.backend.member.application.port.out.FurtherQuestionRepository;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.FurtherQuestion;
import com.trendizm.backend.member.domain.entity.Member;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import com.trendizm.backend.member.application.port.out.MemberFurtherAnswerRepository;
import com.trendizm.backend.member.domain.entity.MemberFurtherAnswer;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** 가입 직후 추가정보 입력(사용자화 정보, 3.5, #142). 질문은 서버를 켤 때 FurtherQuestionInitializer가 넣어 둔다 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MemberFurtherControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private MemberRepository memberRepository;
    @Autowired private MemberService memberService;
    @Autowired private FurtherQuestionRepository questionRepository;
    @Autowired private FurtherQuestionOptionRepository optionRepository;
    @Autowired private MemberFurtherAnswerRepository answerRepository;
    @Autowired private TokenProvider tokenProvider;

    private Long memberId;

    @BeforeEach
    void setUp() {
        memberId = memberRepository.save(Member.create("me@test.com", "encoded", "내닉네임", false)).getId();
    }

    private String bearer(Long id) {
        return "Bearer " + tokenProvider.createAccessToken(id, "USER");
    }

    /** 질문 code의 선택지 label → 선택지 id */
    private Long option(String code, String label) {
        Long questionId = questionRepository.findAllByOrderBySortOrderAsc().stream()
                .filter(question -> question.getCode().equals(code))
                .map(FurtherQuestion::getId).findFirst().orElseThrow();
        return optionRepository.findAllByOrderByQuestionIdAscSortOrderAsc().stream()
                .filter(option -> option.getQuestionId().equals(questionId) && option.getLabel().equals(label))
                .findFirst().orElseThrow().getId();
    }

    private ResultActions save(Long... optionIds) throws Exception {
        String ids = List.of(optionIds).stream().map(String::valueOf).collect(Collectors.joining(","));
        return mockMvc.perform(put("/api/members/me/further")
                .header(HttpHeaders.AUTHORIZATION, bearer(memberId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"optionIds\": [" + ids + "]}"));
    }

    @Test
    @DisplayName("질문 10개를 화면 순서대로, 선택지와 함께 준다. 아직 답하지 않았으면 고른 답이 비어 있다")
    void 질문_조회() throws Exception {
        mockMvc.perform(get("/api/members/me/further").header(HttpHeaders.AUTHORIZATION, bearer(memberId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions", hasSize(10)))
                .andExpect(jsonPath("$.questions[*].code", contains("hobbies", "interests", "platforms", "formats",
                        "genres", "productCategories", "ageGroup", "gender", "mbti", "occupation")))
                .andExpect(jsonPath("$.questions[0].multiple").value(true))
                .andExpect(jsonPath("$.questions[0].min").value(5))
                .andExpect(jsonPath("$.questions[0].options", hasSize(20)))
                .andExpect(jsonPath("$.questions[0].options[0].label").value("독서"))
                .andExpect(jsonPath("$.questions[6].multiple").value(false))
                .andExpect(jsonPath("$.selectedOptionIds", empty()));
    }

    @Test
    @DisplayName("고른 답을 저장하고, 다시 저장하면 전에 고른 답은 지우고 새로 보낸 답만 남긴다")
    void 저장과_다시_저장() throws Exception {
        Long reading = option("hobbies", "독서");
        Long cooking = option("hobbies", "요리");
        Long twenties = option("ageGroup", "20대 초반");
        save(reading, cooking, twenties).andExpect(status().isOk())
                .andExpect(jsonPath("$.selectedOptionIds", hasSize(3)));

        Long thirties = option("ageGroup", "30대");
        save(reading, thirties).andExpect(status().isOk());

        mockMvc.perform(get("/api/members/me/further").header(HttpHeaders.AUTHORIZATION, bearer(memberId)))
                .andExpect(jsonPath("$.selectedOptionIds", contains(
                        (int) Math.min(reading, thirties), (int) Math.max(reading, thirties))));
    }

    @Test
    @DisplayName("다시 저장할 때 그대로인 답은 지우지 않고(행 id 유지), 빠진 답만 지우고 새 답만 넣는다")
    void 바뀐_답만_저장() throws Exception {
        Long reading = option("hobbies", "독서");
        Long cooking = option("hobbies", "요리");
        save(reading, cooking).andExpect(status().isOk());
        Long readingRowId = rowId(reading);

        Long travel = option("hobbies", "여행");
        save(reading, travel).andExpect(status().isOk());

        assertThat(rowId(reading)).isEqualTo(readingRowId);
        assertThat(answerRepository.findByUserId(memberId)).extracting(MemberFurtherAnswer::getOptionId)
                .containsExactlyInAnyOrder(reading, travel);
    }

    private Long rowId(Long optionId) {
        return answerRepository.findByUserId(memberId).stream()
                .filter(answer -> answer.getOptionId().equals(optionId))
                .findFirst().orElseThrow().getId();
    }

    @Test
    @DisplayName("빈 목록을 보내면 답을 모두 지운다 (질문을 모두 건너뛴 경우)")
    void 모두_건너뛰기() throws Exception {
        save(option("hobbies", "독서")).andExpect(status().isOk());

        save().andExpect(status().isOk()).andExpect(jsonPath("$.selectedOptionIds", empty()));
    }

    @Test
    @DisplayName("하나만 고르는 질문에 둘을 보내거나, 없는 선택지를 보내면 400이고 전에 고른 답은 그대로다")
    void 잘못된_답() throws Exception {
        Long reading = option("hobbies", "독서");
        save(reading).andExpect(status().isOk());

        save(option("ageGroup", "10대"), option("ageGroup", "30대"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEMBER_INVALID_FURTHER_ANSWER"));
        save(reading, 999_999L)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEMBER_INVALID_FURTHER_ANSWER"));

        mockMvc.perform(get("/api/members/me/further").header(HttpHeaders.AUTHORIZATION, bearer(memberId)))
                .andExpect(jsonPath("$.selectedOptionIds", contains(reading.intValue())));
    }

    @Test
    @DisplayName("답 목록이 없거나 빈 값이 있으면 400")
    void 요청_형식() throws Exception {
        mockMvc.perform(put("/api/members/me/further")
                        .header(HttpHeaders.AUTHORIZATION, bearer(memberId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/members/me/further")
                        .header(HttpHeaders.AUTHORIZATION, bearer(memberId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"optionIds\": [null]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("로그인하지 않으면 401")
    void 로그인_필요() throws Exception {
        mockMvc.perform(get("/api/members/me/further")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/members/me/further").contentType(MediaType.APPLICATION_JSON)
                .content("{\"optionIds\": []}")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("findProfiles: 연령대·성별·MBTI를 선택지 이름 그대로 주고, '응답하지 않음'과 답하지 않은 회원은 null이다")
    void 다른_도메인에_넘기는_정보() throws Exception {
        save(option("ageGroup", "20대 초반"), option("gender", "응답하지 않음"), option("hobbies", "독서"))
                .andExpect(status().isOk());
        Long silent = memberRepository.save(Member.create("silent@test.com", "encoded", "조용한회원", false)).getId();

        Map<Long, MemberProfile> profiles = memberService.findProfiles(List.of(memberId, silent, 999_999L));

        assertThat(profiles.get(memberId)).isEqualTo(new MemberProfile("20대 초반", null, null));
        assertThat(profiles.get(silent)).isEqualTo(MemberProfile.EMPTY);
        assertThat(profiles.get(999_999L)).isEqualTo(MemberProfile.EMPTY);
    }

    @Test
    @DisplayName("선택지 이름은 추천 아이템의 등록자 연령대·성별 칼럼(10자)에 들어간다")
    void 선택지_길이() {
        List<String> codes = List.of("ageGroup", "gender");
        List<Long> questionIds = questionRepository.findAllByOrderBySortOrderAsc().stream()
                .filter(question -> codes.contains(question.getCode())).map(FurtherQuestion::getId).toList();
        assertThat(optionRepository.findAllByOrderByQuestionIdAscSortOrderAsc()).filteredOn(
                        option -> questionIds.contains(option.getQuestionId()))
                .allSatisfy(option -> assertThat(option.getLabel().length()).isLessThanOrEqualTo(10));
    }
}
