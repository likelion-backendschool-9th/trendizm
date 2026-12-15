package com.trendizm.backend.auth.application.port.in;

import com.trendizm.backend.auth.application.dto.AuthCheckEmailResponse;
import com.trendizm.backend.auth.application.dto.AuthCheckNicknameResponse;
import com.trendizm.backend.auth.application.dto.AuthLoginResponse;
import com.trendizm.backend.auth.application.dto.AuthMeResponse;
import com.trendizm.backend.auth.application.dto.AuthReissueResponse;
import com.trendizm.backend.auth.application.dto.AuthRestoreResponse;
import com.trendizm.backend.auth.application.dto.AuthSignupResponse;
import com.trendizm.backend.auth.application.dto.LoginMemberResponse;
import com.trendizm.backend.auth.application.exception.AuthErrorCode;
import com.trendizm.backend.auth.application.port.AuthService;
import com.trendizm.backend.auth.application.port.out.external.EmailVerificationStore;
import com.trendizm.backend.auth.application.port.out.external.RefreshTokenEntry;
import com.trendizm.backend.auth.application.port.out.external.RefreshTokenStore;
import com.trendizm.backend.auth.application.port.out.external.TokenProvider;
import com.trendizm.backend.auth.config.JwtProperties;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.CommonErrorCode;
import com.trendizm.backend.member.application.dto.MemberCredentialsResponse;
import com.trendizm.backend.member.application.dto.MemberResponse;
import com.trendizm.backend.member.application.dto.MemberSuspensionResponse;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.port.MemberService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 회원 정보는 member 도메인이 저장하고, auth는 MemberService(in 포트)로만 호출한다 */
@Service
@Transactional(readOnly = true)
public class AuthServiceImpl implements AuthService {

    /** 이용 제한이 끝나는 시각. 서버 시간대(운영은 Asia/Seoul)의 시각을 그대로 보여 준다 */
    private static final DateTimeFormatter SUSPENDED_UNTIL = DateTimeFormatter.ofPattern("yyyy년 M월 d일 HH:mm");

    private final MemberService memberService;
    private final PasswordEncoder passwordEncoder;
    private final TokenProvider tokenProvider;
    private final RefreshTokenStore refreshTokenStore;
    private final EmailVerificationStore emailVerificationStore;
    private final JwtProperties jwtProperties;
    private final Clock clock;

    /** 없는 이메일로 로그인할 때도 비밀번호 비교 시간을 들여, 응답 시간으로 가입 여부를 알 수 없게 한다 */
    private final String dummyPasswordHash;

    public AuthServiceImpl(MemberService memberService, PasswordEncoder passwordEncoder,
            TokenProvider tokenProvider, RefreshTokenStore refreshTokenStore,
            EmailVerificationStore emailVerificationStore, JwtProperties jwtProperties, Clock clock) {
        this.memberService = memberService;
        this.passwordEncoder = passwordEncoder;
        this.tokenProvider = tokenProvider;
        this.refreshTokenStore = refreshTokenStore;
        this.emailVerificationStore = emailVerificationStore;
        this.jwtProperties = jwtProperties;
        this.clock = clock;
        this.dummyPasswordHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    @Override
    @Transactional
    public AuthSignupResponse signup(String email, String password, String nickname, boolean marketingAgreed,
                                     String emailVerificationToken) {
        // 인증 표시는 가입에 성공한 뒤에 지운다. 먼저 지우면 닉네임 중복 같은 오류로 가입이 실패했을 때 인증을 다시 해야 한다
        String normalizedEmail = EmailVerificationServiceImpl.normalize(email);
        if (!EmailVerificationServiceImpl.matchesToken(emailVerificationStore, normalizedEmail, emailVerificationToken)) {
            throw new BusinessException(AuthErrorCode.EMAIL_NOT_VERIFIED);
        }
        Long memberId = memberService.register(new RegisterMemberCommand(
                email, passwordEncoder.encode(password), nickname, marketingAgreed));
        emailVerificationStore.clearVerified(normalizedEmail);
        return issueTokens(memberService.getMember(memberId), false, now(), AuthSignupResponse::new);
    }

    @Override
    public AuthCheckEmailResponse checkEmail(String email) {
        return new AuthCheckEmailResponse(memberService.isEmailAvailable(email));
    }

    @Override
    public AuthCheckNicknameResponse checkNickname(String nickname) {
        return new AuthCheckNicknameResponse(memberService.isNicknameAvailable(nickname));
    }

    @Override
    public AuthLoginResponse login(String email, String password, boolean rememberMe) {
        // 로그인 시각은 비밀번호를 확인하기 전에 잡는다. 확인한 뒤에 잡으면, 그 사이 다른 기기에서 비밀번호를 바꿨을 때
        // 옛 비밀번호로 한 로그인이 변경 시각보다 늦은 것으로 기록되어 재발급 검사(loginAt < credentialsChangedAt)를 통과한다
        Instant loginAt = now();
        MemberCredentialsResponse credentials = memberService.findCredentials(email).orElse(null);
        if (credentials == null) {
            passwordEncoder.matches(password, dummyPasswordHash);
            throw new BusinessException(AuthErrorCode.LOGIN_FAILED);
        }
        if (!passwordEncoder.matches(password, credentials.encodedPassword())) {
            throw new BusinessException(AuthErrorCode.LOGIN_FAILED);
        }
        // 비밀번호가 맞을 때만 탈퇴 처리 중임을 알려 준다(복구 안내). 복구 기간이 지났으면 없는 계정처럼 실패한다
        if (credentials.withdrawn()) {
            if (isRestorable(credentials)) {
                // 이용 제한 회원은 복구해도 로그인할 수 없으니 복구 안내 대신 이용 제한을 알려 준다
                requireNotSuspended(credentials.id());
                throw new BusinessException(AuthErrorCode.MEMBER_WITHDRAWN_RESTORABLE,
                        "탈퇴 처리 중인 계정입니다. " + daysLeft(credentials) + "일 안에 복구하면 다시 이용할 수 있어요.");
            }
            throw new BusinessException(AuthErrorCode.LOGIN_FAILED);
        }
        // 비밀번호가 맞을 때만 알려 준다. 틀린 비밀번호로는 이용 제한 여부를 알 수 없다
        requireNotSuspended(credentials.id());
        return issueTokens(memberService.getMember(credentials.id()), rememberMe, loginAt, AuthLoginResponse::new);
    }

    @Override
    public AuthReissueResponse reissue(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BusinessException(AuthErrorCode.INVALID_REFRESH_TOKEN);
        }
        RefreshTokenEntry entry = refreshTokenStore.consume(refreshToken)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.INVALID_REFRESH_TOKEN));
        MemberResponse member;
        try {
            member = memberService.getMember(entry.memberId());
        } catch (BusinessException e) {
            throw new BusinessException(AuthErrorCode.INVALID_REFRESH_TOKEN);
        }
        if (member.withdrawn()) {
            throw new BusinessException(AuthErrorCode.INVALID_REFRESH_TOKEN);
        }
        // 로그인 중에 이용이 제한되면 재발급을 막는다. 쓴 리프레시 토큰은 consume에서 이미 지워졌다.
        // 이미 발급된 액세스 토큰은 만료(30분)까지 쓸 수 있다
        requireNotSuspended(member.id());
        // 비밀번호를 바꾸기 전에 로그인한 기기는 다시 로그인해야 한다(모든 기기 로그아웃)
        if (member.credentialsChangedAt() != null && entry.loginAt().isBefore(member.credentialsChangedAt())) {
            throw new BusinessException(AuthErrorCode.INVALID_REFRESH_TOKEN);
        }
        // 로그인 시각은 처음 로그인한 시각을 그대로 이어 간다. 재발급 시각으로 바꾸면 위 확인이 무의미해진다
        return issueTokens(member, entry.rememberMe(), entry.loginAt(), AuthReissueResponse::new);
    }

    @Override
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        refreshTokenStore.revoke(refreshToken);
    }

    @Override
    public AuthMeResponse me(Long memberId) {
        MemberResponse member;
        try {
            member = memberService.getMember(memberId);
        } catch (BusinessException e) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        if (member.withdrawn()) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        requireNotSuspended(member.id());
        return new AuthMeResponse(member.id(), member.nickname(), member.role());
    }

    /**
     * 저장은 member가 "비밀번호가 확인한 그대로일 때만" 한다(MemberService.changePassword, DB 값으로 비교하는 조건부 UPDATE).
     * 확인과 저장 사이에 비밀번호 찾기 등으로 비밀번호가 바뀌면, 옛 비밀번호로 확인한 이 변경은 저장되지 않는다
     */
    @Override
    @Transactional
    public void changePassword(Long memberId, String currentPassword, String newPassword) {
        MemberCredentialsResponse credentials = activeCredentials(memberId);
        requireNotSuspended(credentials.id());
        if (!passwordEncoder.matches(currentPassword, credentials.encodedPassword())) {
            throw new BusinessException(AuthErrorCode.WRONG_CURRENT_PASSWORD);
        }
        if (passwordEncoder.matches(newPassword, credentials.encodedPassword())) {
            throw new BusinessException(AuthErrorCode.SAME_AS_CURRENT_PASSWORD);
        }
        if (!memberService.changePassword(memberId, credentials.encodedPassword(), passwordEncoder.encode(newPassword),
                now())) {
            throw credentialsChanged(memberId);
        }
    }

    /** changePassword와 같은 이유로, 탈퇴는 비밀번호가 확인한 그대로일 때만 한다 */
    @Override
    @Transactional
    public void withdraw(Long memberId, String password) {
        MemberCredentialsResponse credentials = activeCredentials(memberId);
        requireNotSuspended(credentials.id());
        if ("ADMIN".equals(credentials.role())) {
            throw new BusinessException(AuthErrorCode.ADMIN_CANNOT_WITHDRAW);
        }
        if (!passwordEncoder.matches(password, credentials.encodedPassword())) {
            throw new BusinessException(AuthErrorCode.WRONG_CURRENT_PASSWORD);
        }
        if (!memberService.withdraw(memberId, credentials.encodedPassword(), now())) {
            throw credentialsChanged(memberId);
        }
    }

    /** 회원의 로그인 정보. 회원이 없거나 탈퇴했으면 UNAUTHORIZED */
    private MemberCredentialsResponse activeCredentials(Long memberId) {
        MemberCredentialsResponse credentials;
        try {
            credentials = memberService.getCredentials(memberId);
        } catch (BusinessException e) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        if (credentials.withdrawn()) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        return credentials;
    }

    /**
     * 확인한 뒤 저장하지 못한 이유를 다시 읽어 고른다. 그사이 탈퇴했거나 없어졌으면 activeCredentials가 UNAUTHORIZED를 던지고,
     * 아니면 비밀번호가 바뀐 것이므로(비밀번호 찾기, 다른 기기의 변경) 확인한 비밀번호가 더는 현재 비밀번호가 아니다(WRONG_CURRENT_PASSWORD)
     */
    private BusinessException credentialsChanged(Long memberId) {
        activeCredentials(memberId);
        return new BusinessException(AuthErrorCode.WRONG_CURRENT_PASSWORD);
    }

    @Override
    @Transactional
    public AuthRestoreResponse restore(String email, String password, boolean rememberMe) {
        // 로그인과 같은 이유로 로그인 시각을 비밀번호 확인 전에 잡는다
        Instant loginAt = now();
        MemberCredentialsResponse credentials = memberService.findCredentials(email).orElse(null);
        if (credentials == null) {
            passwordEncoder.matches(password, dummyPasswordHash);
            throw new BusinessException(AuthErrorCode.LOGIN_FAILED);
        }
        if (!passwordEncoder.matches(password, credentials.encodedPassword())) {
            throw new BusinessException(AuthErrorCode.LOGIN_FAILED);
        }
        if (credentials.withdrawn() && !isRestorable(credentials)) {
            throw new BusinessException(AuthErrorCode.LOGIN_FAILED);
        }
        // 이용 제한은 복구하기 전에 확인한다. 복구 뒤에 확인하면 탈퇴만 풀리고(트랜잭션이 되돌리긴 하지만) 로그인은 막히는 이상한 흐름이 된다
        requireNotSuspended(credentials.id());
        if (credentials.withdrawn()) {
            memberService.restore(credentials.id());
        }
        return issueTokens(memberService.getMember(credentials.id()), rememberMe, loginAt, AuthRestoreResponse::new);
    }

    /** 탈퇴 후 복구 기간(30일)이 아직 남았는지 */
    private boolean isRestorable(MemberCredentialsResponse credentials) {
        return credentials.restoreDeadline() != null && now().isBefore(credentials.restoreDeadline());
    }

    /** 복구 기간이 며칠 남았는지. 하루가 안 남았어도 1일로 보여 준다 */
    private long daysLeft(MemberCredentialsResponse credentials) {
        long seconds = Duration.between(now(), credentials.restoreDeadline()).getSeconds();
        return Math.max(1, (seconds + 86_399) / 86_400);
    }

    /** 리프레시 토큰에 밀리초까지만 저장하므로 비교할 시각도 밀리초로 맞춘다 */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MILLIS);
    }

    /** 이용 제한 중이면 언제까지, 왜 제한됐는지 알려 주며 막는다. 본인임을 확인한 뒤(비밀번호·토큰)에만 부른다 */
    private void requireNotSuspended(Long memberId) {
        memberService.findSuspension(memberId).ifPresent(suspension -> {
            throw new BusinessException(AuthErrorCode.MEMBER_SUSPENDED, suspendedMessage(suspension));
        });
    }

    /** 예: "2026년 12월 10일 18:00까지 이용이 제한되었습니다. 사유: 욕설·비방 (댓글에서 반복해서 욕설을 했습니다.)" */
    private static String suspendedMessage(MemberSuspensionResponse suspension) {
        String period = suspension.endsAt() == null
                ? "이용이 영구 제한되었습니다."
                : suspension.endsAt().format(SUSPENDED_UNTIL) + "까지 이용이 제한되었습니다.";
        String detail = suspension.detail() == null ? "" : " (" + suspension.detail() + ")";
        return period + " 사유: " + suspension.reason() + detail;
    }

    /** 토큰을 발급해 URL별 응답(로그인·가입·재발급·복구)의 생성자로 만든다 */
    private <R> R issueTokens(MemberResponse member, boolean rememberMe, Instant loginAt,
                              TokenResponseFactory<R> factory) {
        String accessToken = tokenProvider.createAccessToken(member.id(), member.role());
        String refreshToken = refreshTokenStore.issue(member.id(), rememberMe, loginAt);
        return factory.of(
                new LoginMemberResponse(member.id(), member.nickname(), member.role()),
                accessToken, jwtProperties.accessTokenTtl().toSeconds(),
                refreshToken, jwtProperties.refreshTokenTtl().toSeconds(),
                rememberMe);
    }

    /** 토큰 응답 record의 생성자 */
    private interface TokenResponseFactory<R> {

        R of(LoginMemberResponse member, String accessToken, long accessTokenExpiresIn, String refreshToken,
             long refreshTokenExpiresIn, boolean rememberMe);
    }
}
