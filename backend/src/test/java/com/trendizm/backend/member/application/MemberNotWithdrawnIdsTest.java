package com.trendizm.backend.member.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.member.application.dto.command.SanctionMemberCommand;
import com.trendizm.backend.member.application.port.MemberAdminService;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 탈퇴하지 않은 회원 id만 고르기 (평점 공통 특성 TOP5에서 후기 작성자 중 탈퇴 회원 빼기, #11) */
@SpringBootTest
@Transactional
class MemberNotWithdrawnIdsTest {

    @Autowired private MemberService memberService;
    @Autowired private MemberAdminService memberAdminService;
    @Autowired private MemberRepository memberRepository;

    private int sequence;

    private Long member() {
        sequence++;
        return memberRepository.save(Member.create("active" + sequence + "@test.com", "encoded", "활동회원" + sequence,
                false)).getId();
    }

    @Test
    @DisplayName("탈퇴한 회원과 없는 id는 빼고, 같은 id는 한 번만 담는다")
    void 탈퇴_회원_제외() {
        Long stay = member();
        Long other = member();
        Long leave = member();
        memberService.withdraw(leave, "encoded", Instant.now());

        List<Long> result = memberService.findNotWithdrawnMemberIds(List.of(stay, leave, other, stay, Long.MAX_VALUE));

        assertThat(result).containsExactlyInAnyOrder(stay, other);
    }

    @Test
    @DisplayName("이용 제한(정지)된 회원은 탈퇴한 것이 아니라서 포함한다")
    void 이용_제한_회원_포함() {
        Long admin = member();
        Long suspended = member();
        memberAdminService.sanction(new SanctionMemberCommand(suspended, admin, "7d", "abuse", null));

        assertThat(memberService.findSuspension(suspended)).isPresent();
        assertThat(memberService.findNotWithdrawnMemberIds(List.of(suspended))).containsExactly(suspended);
    }

    @Test
    @DisplayName("익명화한 회원도 탈퇴 회원이라 뺀다")
    void 익명화_회원_제외() {
        Long stay = member();
        Member leave = memberRepository.findById(member()).orElseThrow();
        leave.withdraw(Instant.now().minus(Member.RESTORE_PERIOD).minusSeconds(1));
        leave.anonymize(Instant.now());

        assertThat(memberService.findNotWithdrawnMemberIds(List.of(stay, leave.getId()))).containsExactly(stay);
        assertThat(memberRepository.findById(leave.getId()).orElseThrow().isAnonymized()).isTrue();
    }

    @Test
    @DisplayName("회원 id가 나눠 조회하는 단위(1,000명)를 넘어도 모두 돌려준다")
    void 나눠_조회() {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 1_001; i++) {
            ids.add(member());
        }

        assertThat(memberService.findNotWithdrawnMemberIds(ids)).containsExactlyInAnyOrderElementsOf(ids);
    }

    @Test
    @DisplayName("빈 목록이면 조회하지 않고 빈 목록")
    void 빈_요청() {
        assertThat(memberService.findNotWithdrawnMemberIds(List.of())).isEmpty();
    }
}
