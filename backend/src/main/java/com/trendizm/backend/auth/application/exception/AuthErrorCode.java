package com.trendizm.backend.auth.application.exception;

import com.trendizm.backend.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum AuthErrorCode implements ErrorCode {

    /** 이메일이 없을 때와 비밀번호가 틀릴 때를 구분하지 않는다(가입 여부가 드러나지 않게) */
    LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "로그인이 만료되었습니다. 다시 로그인해 주세요."),
    /** 관리자가 이용을 제한한 회원. 로그인할 때는 비밀번호가 맞을 때만 이 코드를 준다(제한 여부가 드러나지 않게) */
    MEMBER_SUSPENDED(HttpStatus.FORBIDDEN, "이용이 제한된 계정입니다."),

    /** 비밀번호 변경: 현재 비밀번호가 틀림 */
    WRONG_CURRENT_PASSWORD(HttpStatus.BAD_REQUEST, "현재 비밀번호가 올바르지 않습니다."),

    /** 비밀번호 변경: 새 비밀번호가 현재 비밀번호와 같음 */
    SAME_AS_CURRENT_PASSWORD(HttpStatus.BAD_REQUEST, "새 비밀번호가 현재 비밀번호와 같습니다."),

    /**
     * 로그인: 비밀번호는 맞지만 탈퇴 처리 중(30일 안)인 계정. 화면은 복구(/api/auth/restore)를 권한다.
     * 실제 메시지에는 남은 일수가 들어간다. 비밀번호가 틀리면 이 코드 대신 LOGIN_FAILED라 탈퇴 여부가 드러나지 않는다
     */
    MEMBER_WITHDRAWN_RESTORABLE(HttpStatus.FORBIDDEN, "탈퇴 처리 중인 계정입니다. 복구하면 다시 이용할 수 있어요."),

    /** 탈퇴: 관리자 계정은 탈퇴할 수 없음 */
    ADMIN_CANNOT_WITHDRAW(HttpStatus.FORBIDDEN, "관리자 계정은 탈퇴할 수 없습니다."),

    /** 가입: 이메일 인증을 마치지 않았거나, 인증한 지 30분이 지남 */
    EMAIL_NOT_VERIFIED(HttpStatus.BAD_REQUEST, "이메일 인증을 먼저 해 주세요."),

    /** 이메일 인증: 이미 가입했거나 탈퇴 후 익명화 전인 이메일. 가입 화면의 중복 확인과 같은 문구 */
    EMAIL_ALREADY_REGISTERED(HttpStatus.CONFLICT, "이미 가입했거나 탈퇴 후 30일이 지나지 않은 이메일입니다."),

    /** 이메일 인증: 1분 안에 다시 요청 */
    EMAIL_CODE_COOLDOWN(HttpStatus.TOO_MANY_REQUESTS, "인증번호는 1분에 한 번 받을 수 있어요. 잠시 후 다시 시도해 주세요."),

    /** 이메일 인증: 이 이메일 또는 서버 전체의 하루 발송 수를 넘음 */
    EMAIL_SEND_LIMIT(HttpStatus.TOO_MANY_REQUESTS, "오늘은 인증번호를 더 보낼 수 없어요. 내일 다시 시도해 주세요."),

    /** 이메일 인증: 메일 서버 오류로 보내지 못함 */
    EMAIL_SEND_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "인증 메일을 보내지 못했어요. 잠시 후 다시 시도해 주세요."),

    /** 이메일 인증: 번호가 틀림. 실제 메시지에는 남은 횟수가 들어간다 */
    EMAIL_CODE_MISMATCH(HttpStatus.BAD_REQUEST, "인증번호가 맞지 않아요."),

    /** 이메일 인증: 번호가 없거나 10분이 지났거나 5번 틀림. 다시 받아야 한다 */
    EMAIL_CODE_EXPIRED(HttpStatus.BAD_REQUEST, "인증번호가 만료됐어요. 인증번호를 다시 받아 주세요."),

    /** 비밀번호 찾기: 같은 이메일로 1분 안에 다시 요청. 계정이 없는 이메일에도 똑같이 준다 */
    PASSWORD_RESET_COOLDOWN(HttpStatus.TOO_MANY_REQUESTS, "재설정 메일은 1분에 한 번 요청할 수 있어요. 잠시 후 다시 시도해 주세요."),

    /** 비밀번호 찾기: 이 이메일의 하루 요청 수(5번)를 넘음. 계정이 없는 이메일에도 똑같이 준다 */
    PASSWORD_RESET_LIMIT(HttpStatus.TOO_MANY_REQUESTS, "오늘은 재설정 메일을 더 요청할 수 없어요. 내일 다시 시도해 주세요."),

    /**
     * 가입 인증번호·비밀번호 찾기 메일: 같은 IP에서 하루에 요청할 수 있는 수(두 메일을 합쳐 센다)를 넘음.
     * 한 곳에서 서버 전체 하루 발송 상한을 다 쓰지 못하게 한다. 비밀번호 찾기는 회원 조회 전에 세서 가입 여부가 드러나지 않는다
     */
    MAIL_IP_LIMIT(HttpStatus.TOO_MANY_REQUESTS, "이 네트워크에서 오늘 요청할 수 있는 메일 수를 넘었어요. 내일 다시 시도해 주세요."),

    /** 비밀번호 찾기: 링크가 없거나 30분이 지났거나 이미 썼거나 더 새 링크가 있음. 다시 요청해야 한다 */
    PASSWORD_RESET_TOKEN_INVALID(HttpStatus.BAD_REQUEST, "링크가 만료됐거나 이미 사용됐어요. 비밀번호 찾기를 다시 요청해 주세요.");

    private final HttpStatus status;
    private final String message;

    AuthErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }
}
