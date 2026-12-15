package com.trendizm.backend.member.application;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.dto.command.SanctionMemberCommand;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.trendizm.backend.member.application.exception.MemberErrorCode;
import com.trendizm.backend.member.application.port.MemberAdminService;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** 같은 회원을 동시에 바꿔도 서로 되돌리거나 섞이지 않는지(회원 정보, 이용 제한, 익명화와 복구). 실제로 커밋하므로 테스트 뒤에 지운다 */
@SpringBootTest
class MemberSuspensionConcurrencyTest {

    @Autowired private MemberAdminService memberAdminService;
    @Autowired private MemberService memberService;
    @Autowired private MemberRepository memberRepository;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long memberId;

    @BeforeEach
    void setUp() {
        memberId = memberService.register(new RegisterMemberCommand("race@test.com", "encoded", "겹침", false));
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM member_sanctions WHERE user_id = ?", memberId);
        jdbcTemplate.update("DELETE FROM users WHERE id = ?", memberId);
    }

    @Test
    @DisplayName("닉네임을 바꾸는 트랜잭션이 끝나기 전에 비밀번호를 바꿔도 옛 비밀번호로 돌아가지 않는다")
    void 닉네임과_비밀번호_변경이_겹침() {
        transactionTemplate.executeWithoutResult(status -> {
            Member member = memberRepository.findById(memberId).orElseThrow();
            // 다른 기기에서 바꾼 비밀번호가 먼저 커밋된다
            CompletableFuture.runAsync(() -> memberService.changePassword(memberId, "encoded", "new-encoded", Instant.now())).join();
            member.changeNickname("바뀐이름");
        });

        Member member = memberRepository.findById(memberId).orElseThrow();
        assertThat(member.getPassword()).isEqualTo("new-encoded");
        assertThat(member.getNickname()).isEqualTo("바뀐이름");
    }

    @Test
    @DisplayName("관리자들이 동시에 제한해도 하나만 저장되고 나머지는 MEMBER_ALREADY_SANCTIONED")
    void 동시_제한() {
        List<CompletableFuture<String>> requests = IntStream.range(0, 5)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> {
                    try {
                        memberAdminService.sanction(new SanctionMemberCommand(memberId, (long) i, "1d", "abuse", null));
                        return "OK";
                    } catch (BusinessException e) {
                        return e.getErrorCode().code();
                    }
                })).toList();

        assertThat(requests.stream().map(CompletableFuture::join))
                .containsOnly("OK", "MEMBER_ALREADY_SANCTIONED").containsOnlyOnce("OK");
        assertThat(memberAdminService.getSanctions(memberId).sanctions()).hasSize(1);
    }

    @Test
    @DisplayName("탈퇴하는 사이 관리자가 이용을 제한하면 탈퇴하지 않는다(탈퇴와 제한이 함께 저장되지 않는다)")
    void 탈퇴와_제한이_겹침() {
        transactionTemplate.executeWithoutResult(status -> {
            // 탈퇴 요청이 회원을 읽고 "제한 중 아님"을 확인한 뒤 관리자의 영구 제한이 먼저 끝난다
            memberRepository.findById(memberId).orElseThrow();
            assertThat(memberService.findSuspension(memberId)).isEmpty();
            CompletableFuture.runAsync(() -> memberAdminService.sanction(
                    new SanctionMemberCommand(memberId, 1L, "permanent", "abuse", null))).join();
            assertThatThrownBy(() -> memberService.withdraw(memberId, "encoded", Instant.now()))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(MemberErrorCode.MEMBER_SANCTIONED);
            status.setRollbackOnly();
        });

        assertThat(memberRepository.findById(memberId).orElseThrow().isWithdrawn()).isFalse();
        assertThat(memberService.findSuspension(memberId)).isPresent();
    }

    @Test
    @DisplayName("복구 기간이 끝나는 순간 익명화와 복구가 겹쳐도 반씩 섞인 계정이 되지 않는다(활동 중인데 이메일이 익명값인 계정)")
    void 익명화와_복구가_겹침() {
        memberService.withdraw(memberId, "encoded", Instant.now().minus(Member.RESTORE_PERIOD).minusSeconds(1));
        transactionTemplate.executeWithoutResult(status -> {
            // 복구 요청이 회원을 읽은 뒤(복구 기간 확인 통과) 익명화 스케줄러가 먼저 끝난다
            memberRepository.findById(memberId).orElseThrow();
            CompletableFuture.runAsync(() -> memberService.anonymizeExpiredWithdrawals(Instant.now())).join();
            try {
                memberService.restore(memberId);
            } catch (BusinessException e) {
                status.setRollbackOnly();
            }
        });

        Member member = memberRepository.findById(memberId).orElseThrow();
        assertThat(member.isAnonymized()).isTrue();
        assertThat(member.isWithdrawn()).isTrue();
    }
}
