package com.trendizm.backend.member.adapter.in.startup;

import com.trendizm.backend.member.application.port.MemberFurtherService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/**
 * 서버를 켤 때 사용자화 정보 질문이 없으면 처음 질문 10개를 넣고, 질문 code마다 회원 정보 항목(user_profile_attributes)을 만든다 (#142).
 * data.sql은 로컬 화면 확인용이라 운영에서는 실행되지 않으므로, 운영·로컬·테스트가 모두 같은 질문을 갖도록 코드로 넣는다.
 * 서버 두 대가 동시에 켜져 둘 다 넣으려 하면 한쪽은 질문 code나 항목 이름 중복으로 막힌다(질문·항목은 한 트랜잭션이라 함께 롤백된다).
 * 다른 쪽이 둘 다 넣은 것이라 그대로 켠다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FurtherQuestionInitializer implements ApplicationRunner {

    private final MemberFurtherService furtherService;

    @Override
    public void run(ApplicationArguments args) {
        try {
            furtherService.initQuestionsIfEmpty();
        } catch (DataIntegrityViolationException e) {
            log.info("사용자화 정보 질문을 다른 서버가 먼저 넣었음");
        }
    }
}
