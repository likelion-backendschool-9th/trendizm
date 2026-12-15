package com.trendizm.backend.member.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.trendizm.backend.auth.application.port.out.external.TokenProvider;
import com.trendizm.backend.member.application.dto.MemberProfileResponse;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.member.application.port.out.FurtherQuestionOptionRepository;
import com.trendizm.backend.member.application.port.out.FurtherQuestionRepository;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.application.port.out.UserProfileAttributeRepository;
import com.trendizm.backend.member.application.port.out.UserProfileValueRepository;
import com.trendizm.backend.member.domain.entity.FurtherQuestion;
import com.trendizm.backend.member.domain.entity.Member;
import com.trendizm.backend.member.domain.entity.UserProfileAttribute;
import com.trendizm.backend.member.domain.entity.UserProfileValue;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * 가입 직후 추가정보 입력(사용자화 정보, 3.5, #142). 질문·선택지·항목은 운영과 같은 db/further-questions.sql로 넣는다
 * (테스트 트랜잭션 안에서 실행되어 테스트가 끝나면 롤백된다)
 */
@SpringBootTest
@Sql(scripts = "classpath:db/further-questions.sql")
@AutoConfigureMockMvc
@Transactional
class MemberFurtherControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private MemberRepository memberRepository;
    @Autowired private MemberService memberService;
    @Autowired private FurtherQuestionRepository questionRepository;
    @Autowired private FurtherQuestionOptionRepository optionRepository;
    @Autowired private UserProfileAttributeRepository attributeRepository;
    @Autowired private UserProfileValueRepository valueRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @PersistenceContext private EntityManager entityManager;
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
    @DisplayName("회원 정보에는 선택지 id가 아니라 '항목(질문 code) = 값(선택지 이름)'으로 저장한다. 여러 개 고르는 항목은 여러 줄이다")
    void 항목_값으로_저장() throws Exception {
        save(option("ageGroup", "20대 초반"), option("hobbies", "독서"), option("hobbies", "요리"))
                .andExpect(status().isOk());

        assertThat(savedValues()).containsExactlyInAnyOrder("ageGroup=20대 초반", "hobbies=독서", "hobbies=요리");
    }

    @Test
    @DisplayName("다시 저장할 때 그대로인 값은 지우지 않고(행 id 유지), 빠진 값만 지우고 새 값만 넣는다")
    void 바뀐_답만_저장() throws Exception {
        Long reading = option("hobbies", "독서");
        Long cooking = option("hobbies", "요리");
        save(reading, cooking).andExpect(status().isOk());
        Long readingRowId = rowId("독서");

        Long travel = option("hobbies", "여행");
        save(reading, travel).andExpect(status().isOk());

        assertThat(rowId("독서")).isEqualTo(readingRowId);
        assertThat(savedValues()).containsExactlyInAnyOrder("hobbies=독서", "hobbies=여행");
    }

    @Test
    @DisplayName("질문의 선택지 이름을 고쳐도 저장된 회원 정보는 그대로다(질문 테이블과 회원 정보 테이블은 연결하지 않는다)")
    void 질문을_고쳐도_회원_정보는_그대로() throws Exception {
        Long early20s = option("ageGroup", "20대 초반");
        save(early20s).andExpect(status().isOk());

        // 테스트 트랜잭션의 영속성 컨텍스트에 남은 선택지를 비워야 고친 이름이 보인다
        entityManager.flush();
        entityManager.clear();
        jdbcTemplate.update("UPDATE further_question_options SET label = '20대 초' WHERE id = ?", early20s);

        assertThat(memberService.findProfiles(List.of(memberId)).get(memberId).ageGroup()).isEqualTo("20대 초반");
        // 화면에는 이름이 같은 선택지가 없으니 고르지 않은 것으로 보인다
        mockMvc.perform(get("/api/members/me/further").header(HttpHeaders.AUTHORIZATION, bearer(memberId)))
                .andExpect(jsonPath("$.selectedOptionIds", empty()));

        // 다른 질문만 고쳐 저장해도(화면은 옛 값을 모르니 보내지 않는다) 옛 값은 지워지지 않는다
        save(option("hobbies", "독서")).andExpect(status().isOk());
        assertThat(memberService.findProfiles(List.of(memberId)).get(memberId).ageGroup()).isEqualTo("20대 초반");
    }

    @Test
    @DisplayName("두 질문에 같은 이름의 선택지가 있어도 항목이 달라 따로 저장된다")
    void 같은_이름_다른_질문() throws Exception {
        save(option("hobbies", "게임"), option("interests", "게임")).andExpect(status().isOk());

        assertThat(savedValues()).containsExactlyInAnyOrder("hobbies=게임", "interests=게임");
    }

    @Test
    @DisplayName("'응답하지 않음'류는 값으로 저장하지 않는다(고른 답으로도 돌아오지 않는다)")
    void 응답하지_않음은_저장하지_않음() throws Exception {
        save(option("gender", "응답하지 않음"), option("ageGroup", "20대 초반"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selectedOptionIds", contains((int) (long) option("ageGroup", "20대 초반"))));

        assertThat(savedValues()).containsExactly("ageGroup=20대 초반");
    }

    @Test
    @DisplayName("질문이 없는 항목의 값은 저장할 때 건드리지 않는다")
    void 질문_없는_항목은_그대로() throws Exception {
        UserProfileAttribute other = attributeRepository.save(UserProfileAttribute.create("otherFeature"));
        valueRepository.saveAll(List.of(UserProfileValue.create(memberId, other.getId(), "값")));

        save(option("hobbies", "독서")).andExpect(status().isOk());
        save().andExpect(status().isOk());

        assertThat(savedValues()).containsExactly("otherFeature=값");
    }

    @Test
    @DisplayName("db/further-questions.sql은 질문 code마다 같은 이름의 회원 정보 항목을 만든다")
    void 질문마다_항목() {
        List<String> codes = questionRepository.findAllByOrderBySortOrderAsc().stream()
                .map(FurtherQuestion::getCode).toList();
        assertThat(attributeRepository.findAll()).extracting(UserProfileAttribute::getAttribute)
                .containsAll(codes);
    }

    /** 이 회원의 저장된 값을 "항목=값"으로 */
    private List<String> savedValues() {
        Map<Long, String> names = attributeRepository.findAll().stream()
                .collect(Collectors.toMap(UserProfileAttribute::getId, UserProfileAttribute::getAttribute));
        return valueRepository.findByUserId(memberId).stream()
                .map(value -> names.get(value.getAttributeId()) + "=" + value.getValue())
                .toList();
    }

    private Long rowId(String value) {
        return valueRepository.findByUserId(memberId).stream()
                .filter(row -> row.getValue().equals(value))
                .findFirst().map(UserProfileValue::getId).orElseThrow();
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

        Map<Long, MemberProfileResponse> profiles = memberService.findProfiles(List.of(memberId, silent, 999_999L));

        assertThat(profiles.get(memberId)).isEqualTo(new MemberProfileResponse("20대 초반", null, null));
        assertThat(profiles.get(silent)).isEqualTo(MemberProfileResponse.EMPTY);
        assertThat(profiles.get(999_999L)).isEqualTo(MemberProfileResponse.EMPTY);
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
