package com.trendizm.backend.auth.adapter.in.web;

import com.trendizm.backend.auth.adapter.in.web.dto.ChangePasswordRequest;
import com.trendizm.backend.auth.adapter.in.web.dto.EmailCodeConfirmRequest;
import com.trendizm.backend.auth.adapter.in.web.dto.EmailCodeRequest;
import com.trendizm.backend.auth.adapter.in.web.dto.LoginRequest;
import com.trendizm.backend.auth.adapter.in.web.dto.WithdrawRequest;
import com.trendizm.backend.auth.adapter.in.web.dto.LogoutRequest;
import com.trendizm.backend.auth.adapter.in.web.dto.PasswordResetConfirmRequest;
import com.trendizm.backend.auth.adapter.in.web.dto.PasswordResetRequest;
import com.trendizm.backend.auth.adapter.in.web.dto.ReissueRequest;
import com.trendizm.backend.auth.adapter.in.web.dto.SignupRequest;
import com.trendizm.backend.auth.application.dto.AuthCheckEmailResponse;
import com.trendizm.backend.auth.application.dto.AuthCheckNicknameResponse;
import com.trendizm.backend.auth.application.dto.AuthEmailVerificationConfirmResponse;
import com.trendizm.backend.auth.application.dto.AuthMeResponse;
import com.trendizm.backend.auth.application.dto.AuthLoginResponse;
import com.trendizm.backend.auth.application.dto.AuthReissueResponse;
import com.trendizm.backend.auth.application.dto.AuthRestoreResponse;
import com.trendizm.backend.auth.application.dto.AuthSignupResponse;
import com.trendizm.backend.auth.application.port.AuthService;
import com.trendizm.backend.auth.application.port.EmailVerificationService;
import com.trendizm.backend.auth.application.port.PasswordResetService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로그인 없이 모든 요청 허용 (auth/adapter/out/security/SecurityConfig의 /api/auth/**). 비밀번호 찾기(/password-reset)도 여기 포함.
 * 단 GET /api/auth/me, PATCH /api/auth/password, POST /api/auth/withdraw는 로그인 필요.
 * 이 API는 브라우저가 아니라 Next 서버(BFF, frontend/app/api)가 호출한다.
 * 토큰은 응답 본문(AuthLoginResponse)으로 주고, 쿠키 저장은 Next 서버가 한다.
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    /**
     * 요청한 사람의 IP. proxy(nginx)가 덮어써서 BFF(frontend/app/api/[...path]/route.ts)가 그대로 넘긴다.
     * 백엔드는 바깥에 포트를 열지 않아(compose.prod.yaml) BFF를 거친 요청만 온다. 메일 요청의 IP별 하루 제한에만 쓴다
     */
    static final String CLIENT_IP_HEADER = "X-Real-IP";

    private final AuthService authService;
    private final EmailVerificationService emailVerificationService;
    private final PasswordResetService passwordResetService;

    /** 가입 전 이메일 인증 1단계: 6자리 인증번호를 메일로 보낸다 */
    @PostMapping("/email-verification")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void sendEmailCode(@Valid @RequestBody EmailCodeRequest request,
                              @RequestHeader(value = CLIENT_IP_HEADER, required = false) String clientIp) {
        emailVerificationService.sendSignupCode(request.email(), clientIp);
    }

    /** 가입 전 이메일 인증 2단계: 번호를 확인하고 가입 토큰을 준다. 이 토큰과 함께 30분 안에 이 이메일로 가입할 수 있다 */
    @PostMapping("/email-verification/confirm")
    public AuthEmailVerificationConfirmResponse confirmEmailCode(@Valid @RequestBody EmailCodeConfirmRequest request) {
        return emailVerificationService.confirmSignupCode(request.email(), request.code());
    }

    /** 이메일 인증을 마친 이메일만 가입할 수 있다. 가입 후 바로 로그인 상태가 된다 */
    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthSignupResponse signup(@Valid @RequestBody SignupRequest request) {
        return authService.signup(request.email(), request.password(), request.nickname(),
                request.marketingAgreed(), request.emailVerificationToken());
    }

    @GetMapping("/check-email")
    public AuthCheckEmailResponse checkEmail(
            @RequestParam @NotBlank(message = "이메일을 입력해 주세요.") @Email(message = "이메일 형식이 아닙니다.")
            String email) {
        return authService.checkEmail(email);
    }

    @GetMapping("/check-nickname")
    public AuthCheckNicknameResponse checkNickname(
            @RequestParam @NotBlank(message = "닉네임을 입력해 주세요.") String nickname) {
        return authService.checkNickname(nickname);
    }

    @PostMapping("/login")
    public AuthLoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request.email(), request.password(), request.rememberMe());
    }

    /** 액세스 토큰이 만료되면 Next 서버가 refresh 토큰을 본문에 담아 호출한다. 본문이 없거나 비어 있으면 401 */
    @PostMapping("/reissue")
    public AuthReissueResponse reissue(@RequestBody(required = false) ReissueRequest request) {
        return authService.reissue(request == null ? null : request.refreshToken());
    }

    /** Next 서버가 refresh_token 쿠키를 본문에 담아 호출한다. 이 기기의 리프레시 토큰만 폐기하고, 쿠키 삭제는 Next 서버가 한다 */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@RequestBody(required = false) LogoutRequest request) {
        authService.logout(request == null ? null : request.refreshToken());
    }

    /** 헤더에 보일 로그인 회원 정보 */
    @GetMapping("/me")
    public AuthMeResponse me(@AuthenticationPrincipal(expression = "id") Long userId) {
        return authService.me(userId);
    }

    /**
     * 비밀번호 변경. 성공하면 204이고, 모든 기기에서 다시 로그인해야 한다.
     * 이 기기의 쿠키 삭제는 Next 서버(frontend/app/api/auth/password)가 한다
     */
    @PatchMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal(expression = "id") Long userId,
            @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(userId, request.currentPassword(), request.newPassword());
    }

    /**
     * 회원 탈퇴. 성공하면 204이고 모든 기기에서 로그아웃된다. 30일 안에는 로그인 화면에서 복구할 수 있다.
     * 이 기기의 쿠키 삭제는 Next 서버(frontend/app/api/auth/withdraw)가 한다
     */
    @PostMapping("/withdraw")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdraw(@AuthenticationPrincipal(expression = "id") Long userId,
            @Valid @RequestBody WithdrawRequest request) {
        authService.withdraw(userId, request.password());
    }

    /** 비밀번호 찾기 1단계: 가입한 이메일이면 재설정 링크를 메일로 보낸다. 가입 여부와 관계없이 204 */
    @PostMapping("/password-reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void requestPasswordReset(@Valid @RequestBody PasswordResetRequest request,
                                     @RequestHeader(value = CLIENT_IP_HEADER, required = false) String clientIp) {
        passwordResetService.requestReset(request.email(), clientIp);
    }

    /**
     * 비밀번호 찾기 2단계: 메일 링크의 토큰으로 새 비밀번호를 저장한다. 성공하면 204이고 모든 기기에서 다시 로그인해야 한다.
     * 이 기기의 쿠키 삭제는 Next 서버(frontend/app/api/auth/password-reset/confirm)가 한다
     */
    @PostMapping("/password-reset/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest request) {
        passwordResetService.confirmReset(request.token(), request.newPassword());
    }

    /** 탈퇴 취소 후 로그인. 요청·응답 형식은 로그인과 같다 */
    @PostMapping("/restore")
    public AuthRestoreResponse restore(@Valid @RequestBody LoginRequest request) {
        return authService.restore(request.email(), request.password(), request.rememberMe());
    }
}
