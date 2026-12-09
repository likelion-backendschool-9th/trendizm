package com.trendizm.backend.member.adapter.in.scheduler;

import com.trendizm.backend.member.application.port.MemberService;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 매일 새벽 4시·5시·6시(한국 시간)에 탈퇴 30일이 지난 회원의 개인정보를 익명화한다 (#95).
 * 사용자가 적은 시간에 돌린다. 서버가 그 시각에 꺼져 있었으면 다음 날 함께 처리된다(아직 익명화하지 않은 회원을 모두 찾는다).
 * 5시·6시는 4시에 실패한 회원을 같은 날 다시 시도하려고 둔다. 모두 성공했으면 할 일이 없다. 6시까지 실패하면 다음 날 다시 시도된다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WithdrawnMemberAnonymizer {

    private final MemberService memberService;

    @Scheduled(cron = "0 0 4-6 * * *", zone = "Asia/Seoul")
    public void anonymize() {
        try {
            int count = memberService.anonymizeExpiredWithdrawals(Instant.now());
            if (count > 0) {
                log.info("탈퇴 30일이 지난 회원 {}명을 익명화함", count);
            }
        } catch (RuntimeException e) {
            log.error("탈퇴 회원 익명화 실패. 다음 실행에서 다시 시도한다", e);
        }
    }
}
