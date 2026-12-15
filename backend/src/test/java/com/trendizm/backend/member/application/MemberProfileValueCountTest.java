package com.trendizm.backend.member.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.member.application.dto.FurtherQuestionResponse;
import com.trendizm.backend.member.application.dto.MemberProfileValueCountResponse;
import com.trendizm.backend.member.application.port.MemberFurtherService;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

/** 회원들이 고른 사용자화 정보 값별 회원 수 (관리자 평점 특성 TOP5, #168). 질문·선택지는 운영과 같은 SQL로 넣는다 */
@SpringBootTest
@Sql(scripts = "classpath:db/further-questions.sql")
@Transactional
class MemberProfileValueCountTest {

    private static final List<String> ATTRIBUTES = List.of("ageGroup", "gender", "hobbies");

    @Autowired private MemberService memberService;
    @Autowired private MemberFurtherService furtherService;
    @Autowired private MemberRepository memberRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    /** (항목, 선택지 이름) → 선택지 id */
    private final Map<List<String>, Long> options = new HashMap<>();
    private int sequence;

    @BeforeEach
    void setUp() {
        for (FurtherQuestionResponse question : furtherService.getFurther(member()).questions()) {
            question.options().forEach(option -> options.put(List.of(question.code(), option.label()), option.id()));
        }
    }

    private Long member() {
        sequence++;
        return memberRepository.save(Member.create("m" + sequence + "@test.com", "encoded", "회원" + sequence, false))
                .getId();
    }

    /** 고를 값을 "항목:이름"으로 받는다. 예: "ageGroup:20대 초반" */
    private Long memberWith(String... answers) {
        Long id = member();
        furtherService.saveFurther(id, Arrays.stream(answers)
                .map(answer -> options.get(List.of(answer.split(":", 2))))
                .toList());
        return id;
    }

    private static Map<String, Long> byKey(List<MemberProfileValueCountResponse> counts) {
        return counts.stream().collect(Collectors.toMap(c -> c.attribute() + ":" + c.value(),
                MemberProfileValueCountResponse::count));
    }

    @Test
    @DisplayName("항목·값별 회원 수를 센다. 여러 개 고르는 항목은 값마다 세고, '선택 안 함'류와 답하지 않은 회원은 세지 않는다")
    void 값별_회원_수() {
        Long a = memberWith("ageGroup:20대 초반", "gender:여성", "hobbies:여행", "hobbies:독서");
        Long b = memberWith("ageGroup:20대 초반", "gender:응답하지 않음", "hobbies:여행");
        Long c = memberWith("ageGroup:선택 안 함", "mbti:ENFP");
        Long silent = member();
        // 요청하지 않은 회원의 값은 세지 않는다
        memberWith("ageGroup:30대");

        Map<String, Long> counts = byKey(memberService.countProfileValues(List.of(a, b, c, silent), ATTRIBUTES));

        assertThat(counts).containsOnly(
                Map.entry("ageGroup:20대 초반", 2L),
                Map.entry("gender:여성", 1L),
                Map.entry("hobbies:여행", 2L),
                Map.entry("hobbies:독서", 1L));
    }

    @Test
    @DisplayName("회원 id가 나눠 세는 단위(1,000명)를 넘어도 합이 맞고, 같은 id를 두 번 넘겨도 한 번만 센다")
    void 나눠_세기() {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 1_001; i++) {
            ids.add(memberWith("ageGroup:10대"));
        }
        ids.add(ids.getFirst());

        Map<String, Long> counts = byKey(memberService.countProfileValues(ids, ATTRIBUTES));

        assertThat(counts).containsOnly(Map.entry("ageGroup:10대", 1_001L));
    }

    @Test
    @DisplayName("하나만 고르는 항목에 값이 둘 남아 있으면(선택지 이름이 바뀐 경우 등) 먼저 저장한 값만 센다. 여러 개 고르는 항목은 값마다 센다")
    void 하나만_고르는_항목() {
        Long a = memberWith("ageGroup:20대 초반", "hobbies:여행", "hobbies:독서");
        // 이름이 바뀌기 전의 옛 값이 나중 행으로 남아 있는 회원
        jdbcTemplate.update("""
                INSERT INTO user_profile_values (user_id, attribute_id, "value")
                SELECT ?, id, '20대(옛 이름)' FROM user_profile_attributes WHERE attribute = 'ageGroup'
                """, a);

        Map<String, Long> counts = byKey(memberService.countProfileValues(List.of(a), ATTRIBUTES));

        assertThat(counts).containsOnly(
                Map.entry("ageGroup:20대 초반", 1L),
                Map.entry("hobbies:여행", 1L),
                Map.entry("hobbies:독서", 1L));
    }

    @Test
    @DisplayName("탈퇴한 회원은 세지 않는다(익명화 전이라 값이 남아 있어도)")
    void 탈퇴_회원() {
        Long stay = memberWith("ageGroup:30대");
        Long leave = memberWith("ageGroup:30대");
        memberService.withdraw(leave, "encoded", Instant.now());

        assertThat(byKey(memberService.countProfileValues(List.of(stay, leave), ATTRIBUTES)))
                .containsOnly(Map.entry("ageGroup:30대", 1L));
    }

    @Test
    @DisplayName("회원이나 항목이 비면 조회하지 않고 빈 목록")
    void 빈_요청() {
        Long a = memberWith("ageGroup:10대");

        assertThat(memberService.countProfileValues(List.of(), ATTRIBUTES)).isEmpty();
        assertThat(memberService.countProfileValues(List.of(a), List.of())).isEmpty();
    }
}
