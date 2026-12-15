package com.trendizm.backend.auth.support;

import com.trendizm.backend.auth.application.port.out.external.VerificationMailSender;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 테스트용 메일 발송. 실제로 보내지 않고 이메일별 마지막 인증번호·재설정 토큰만 기록한다.
 * src/test에 있는 @Component라 모든 @SpringBootTest에서 SmtpVerificationMailSender 대신 쓰인다(@Primary).
 * failNext()를 부르면 다음 한 번은 메일 서버 오류처럼 실패한다.
 */
@Primary
@Component
public class RecordingVerificationMailSender implements VerificationMailSender {

    private final Map<String, String> lastCodes = new ConcurrentHashMap<>();
    private final Map<String, String> lastResetTokens = new ConcurrentHashMap<>();
    private volatile boolean failNext;

    @Override
    public void sendSignupCode(String email, String code) {
        if (failNext) {
            failNext = false;
            throw new IllegalStateException("메일 서버 오류 흉내");
        }
        lastCodes.put(email, code);
    }

    @Override
    public void sendPasswordResetLink(String email, String token) {
        if (failNext) {
            failNext = false;
            throw new IllegalStateException("메일 서버 오류 흉내");
        }
        lastResetTokens.put(email, token);
    }

    public String lastResetToken(String email) {
        return lastResetTokens.get(email);
    }

    public String lastCode(String email) {
        return lastCodes.get(email);
    }

    public void failNext() {
        failNext = true;
    }

    public void clear() {
        lastCodes.clear();
        lastResetTokens.clear();
        failNext = false;
    }
}
