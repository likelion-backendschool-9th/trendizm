package com.trendizm.backend.member.application;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.member.application.dto.RegisterMemberCommand;
import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.member.application.port.MemberAdminService;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** 회원이 자기 정보를 고치는 사이 관리자가 이용을 제한해도 서로 되돌리지 않는지. 실제로 커밋하므로 테스트 뒤에 지운다 */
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
        jdbcTemplate.update("DELETE FROM users WHERE id = ?", memberId);
    }

    @Test
    @DisplayName("닉네임을 바꾸는 트랜잭션이 끝나기 전에 이용을 제한해도 제한이 풀리지 않는다")
    void 닉네임_변경_중_제한() {
        transactionTemplate.executeWithoutResult(status -> {
            Member member = memberRepository.findById(memberId).orElseThrow();
            // 다른 트랜잭션(관리자)이 먼저 커밋한다
            CompletableFuture.runAsync(() -> memberAdminService.changeSuspension(memberId, true)).join();
            member.changeNickname("바뀐이름");
        });

        assertThat(memberService.getMember(memberId).suspended()).isTrue();
        assertThat(memberService.getMember(memberId).nickname()).isEqualTo("바뀐이름");
    }

    @Test
    @DisplayName("복구 기간이 끝나는 순간 익명화와 복구가 겹쳐도 반씩 섞인 계정이 되지 않는다(활동 중인데 이메일이 익명값인 계정)")
    void 익명화와_복구가_겹침() {
        memberService.withdraw(memberId, Instant.now().minus(Member.RESTORE_PERIOD).minusSeconds(1));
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
