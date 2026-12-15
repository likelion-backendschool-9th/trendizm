package com.trendizm.backend.member.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.member.application.dto.FurtherQuestionResponse;
import com.trendizm.backend.member.application.port.MemberFurtherService;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

/** 다른 도메인(피드)에 넘기는 회원 취향 값. 질문·선택지는 운영과 같은 SQL로 넣는다 */
@SpringBootTest
@Sql(scripts = "classpath:db/further-questions.sql")
@Transactional
class MemberPreferenceValuesTest {

    private static final List<String> PREFERENCES = List.of("hobbies", "interests", "genres", "productCategories");

    @Autowired private MemberService memberService;
    @Autowired private MemberFurtherService furtherService;
    @Autowired private MemberRepository memberRepository;

    /** (항목, 선택지 이름) → 선택지 id */
    private final Map<List<String>, Long> options = new HashMap<>();
    private int sequence;

    @BeforeEach
    void setUp() {
        for (FurtherQuestionResponse question : furtherService.getFurther(member()).questions()) {
            question.options().forEach(option -> options.put(List.of(question.code(), option.label()), option.id()));
        }
    }

    @Test
    @DisplayName("회원이 고른 값 중 요청한 항목의 값만, 같은 이름은 한 번만 준다")
    void 회원_취향_값() {
        Long id = memberWith("hobbies:게임", "hobbies:맛집 탐방", "interests:게임", "interests:음식", "ageGroup:20대 초반");

        List<String> values = memberService.findProfileValues(id, PREFERENCES);

        assertThat(values).containsExactlyInAnyOrder("게임", "맛집 탐방", "음식");
        assertThat(memberService.findProfileValues(id, List.of())).isEmpty();
    }

    @Test
    @DisplayName("답하지 않은 회원, 없는 회원, 탈퇴한 회원은 빈 목록이다")
    void 값이_없는_회원() {
        Long silent = member();
        Long withdrawn = memberWith("hobbies:게임");
        memberRepository.findById(withdrawn).orElseThrow().withdraw(Instant.now());

        assertThat(memberService.findProfileValues(silent, PREFERENCES)).isEmpty();
        assertThat(memberService.findProfileValues(9_999_999L, PREFERENCES)).isEmpty();
        assertThat(memberService.findProfileValues(withdrawn, PREFERENCES)).isEmpty();
    }

    private Long member() {
        sequence++;
        return memberRepository.save(Member.create("p" + sequence + "@test.com", "encoded", "취향" + sequence, false))
                .getId();
    }

    /** 고를 값을 "항목:이름"으로 받는다. 예: "hobbies:게임" */
    private Long memberWith(String... answers) {
        Long id = member();
        furtherService.saveFurther(id, Arrays.stream(answers)
                .map(answer -> options.get(List.of(answer.split(":", 2))))
                .toList());
        return id;
    }
}
