package com.trendizm.backend.auth.application.port;

import com.trendizm.backend.auth.application.dto.AuthCheckEmailResponse;
import com.trendizm.backend.auth.application.dto.AuthCheckNicknameResponse;
import com.trendizm.backend.auth.application.dto.AuthLoginResponse;
import com.trendizm.backend.auth.application.dto.AuthMeResponse;
import com.trendizm.backend.auth.application.dto.AuthReissueResponse;
import com.trendizm.backend.auth.application.dto.AuthRestoreResponse;
import com.trendizm.backend.auth.application.dto.AuthSignupResponse;

/** 인증 유스케이스. 로그아웃·비밀번호 찾기 등은 각 작업에서 메서드를 추가한다. */
public interface AuthService {

    /**
     * 회원가입 후 바로 로그인 상태로 만든다(로그인 상태 유지는 꺼진 상태).
     * 이메일 인증(EmailVerificationService)을 30분 안에 마치고 받은 가입 토큰(emailVerificationToken)이 맞아야 가입할 수 있다.
     * 인증하지 않았거나, 30분이 지났거나, 토큰이 다르면 EMAIL_NOT_VERIFIED(400).
     * 이메일·닉네임이 이미 있으면 409 (MemberErrorCode.DUPLICATE_*)
     */
    AuthSignupResponse signup(String email, String password, String nickname, boolean marketingAgreed,
                              String emailVerificationToken);

    AuthCheckEmailResponse checkEmail(String email);

    AuthCheckNicknameResponse checkNickname(String nickname);

    /** 이메일이 없거나, 비밀번호가 틀리거나, 탈퇴한 회원이면 모두 LOGIN_FAILED(401) */
    AuthLoginResponse login(String email, String password, boolean rememberMe);

    /** 리프레시 토큰으로 두 토큰을 새로 발급한다. 쓴 리프레시 토큰은 다시 쓸 수 없다. 실패하면 INVALID_REFRESH_TOKEN(401) */
    AuthReissueResponse reissue(String refreshToken);

    /** 이 기기의 리프레시 토큰을 폐기한다. 토큰이 없거나 이미 없는 토큰이어도 성공으로 본다 */
    void logout(String refreshToken);

    /**
     * 로그인한 회원 정보(헤더 표시용). 토큰은 맞지만 회원이 없거나 탈퇴했으면 UNAUTHORIZED(401),
     * 이용 제한이면 MEMBER_SUSPENDED(403)
     */
    AuthMeResponse me(Long memberId);

    /**
     * 비밀번호 변경. 바꾼 뒤에는 이 기기를 포함한 모든 기기의 리프레시 토큰 재발급이 막힌다(다시 로그인해야 한다).
     * 현재 비밀번호가 틀리면 WRONG_CURRENT_PASSWORD(400), 새 비밀번호가 같으면 SAME_AS_CURRENT_PASSWORD(400),
     * 회원이 없거나 탈퇴했으면 UNAUTHORIZED(401), 이용 제한이면 MEMBER_SUSPENDED(403)
     */
    void changePassword(Long memberId, String currentPassword, String newPassword);

    /**
     * 회원 탈퇴(소프트 삭제). 30일 안에는 로그인 화면에서 복구할 수 있다. 탈퇴 전에 로그인한 모든 기기의 재발급이 막힌다.
     * 비밀번호가 틀리면 WRONG_CURRENT_PASSWORD(400), 관리자면 ADMIN_CANNOT_WITHDRAW(403),
     * 이용 제한이면 MEMBER_SUSPENDED(403), 회원이 없거나 이미 탈퇴했으면 UNAUTHORIZED(401)
     */
    void withdraw(Long memberId, String password);

    /**
     * 탈퇴 취소 후 로그인. 로그인처럼 이메일·비밀번호를 다시 확인한다.
     * 탈퇴하지 않은 계정이면 그냥 로그인한다. 틀리거나 복구 기간(30일)이 지났으면 LOGIN_FAILED(401)
     */
    AuthRestoreResponse restore(String email, String password, boolean rememberMe);
}
