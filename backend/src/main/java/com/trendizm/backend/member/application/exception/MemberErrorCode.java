package com.trendizm.backend.member.application.exception;

import com.trendizm.backend.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 회원 도메인 에러. 예: throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND); */
public enum MemberErrorCode implements ErrorCode {

    MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."),
    /** 관리자 회원 목록: status가 all·active·suspended가 아님 */
    MEMBER_INVALID_STATUS_FILTER(HttpStatus.BAD_REQUEST, "회원 상태는 all, active, suspended 중 하나여야 합니다."),
    /** 관리자 계정은 이용을 제한할 수 없음. 실수로 서로 막으면 풀 사람이 없어진다 */
    MEMBER_ADMIN_SUSPENSION(HttpStatus.CONFLICT, "관리자 계정은 이용을 제한할 수 없습니다."),
    /** 이용 제한 기간이 1d·3d·7d·30d·permanent가 아님 */
    MEMBER_INVALID_SANCTION_PERIOD(HttpStatus.BAD_REQUEST, "제한 기간을 다시 골라 주세요."),
    MEMBER_INVALID_SANCTION_REASON(HttpStatus.BAD_REQUEST, "제한 사유를 다시 골라 주세요."),
    /** 사유가 기타인데 위반 내용이 없음 */
    MEMBER_SANCTION_DETAIL_REQUIRED(HttpStatus.BAD_REQUEST, "기타 사유는 위반 내용을 적어 주세요."),
    /** 위반 내용이 너무 길거나 제어 문자가 있음 */
    MEMBER_INVALID_SANCTION_DETAIL(HttpStatus.BAD_REQUEST, "위반 내용은 500자 이하여야 하고 제어 문자를 쓸 수 없습니다."),
    /** 제한을 푸는 이유가 early·canceled가 아님 */
    MEMBER_INVALID_RELEASE_TYPE(HttpStatus.BAD_REQUEST, "제한을 푸는 이유를 다시 골라 주세요."),
    MEMBER_ALREADY_SANCTIONED(HttpStatus.CONFLICT, "이미 이용이 제한된 회원입니다. 바꾸려면 제한을 푼 뒤 다시 제한해 주세요."),
    /** 탈퇴하는 사이 관리자가 이용을 제한함 */
    MEMBER_SANCTIONED(HttpStatus.FORBIDDEN, "이용이 제한된 계정입니다."),
    MEMBER_SANCTION_NOT_FOUND(HttpStatus.NOT_FOUND, "이용 제한 기록을 찾을 수 없습니다."),
    /** 다른 관리자가 먼저 풀었거나 기간이 끝남 */
    MEMBER_SANCTION_ENDED(HttpStatus.CONFLICT, "이미 풀렸거나 기간이 끝난 이용 제한입니다."),
    /** 사용자화 정보: 없는 선택지를 보냈거나, 하나만 고르는 질문에 둘 이상 고름 */
    MEMBER_INVALID_FURTHER_ANSWER(HttpStatus.BAD_REQUEST, "고를 수 없는 답이 있습니다. 질문을 다시 불러와 주세요."),
    DUPLICATE_EMAIL(HttpStatus.CONFLICT, "이미 가입했거나 탈퇴 후 30일이 지나지 않은 이메일입니다. 탈퇴한 계정이면 로그인해서 복구할 수 있어요."),
    DUPLICATE_NICKNAME(HttpStatus.CONFLICT, "이미 사용 중인 닉네임입니다."),
    /** 동시에 같은 값으로 가입해 DB에서 막힌 경우. 이메일인지 닉네임인지 구분할 수 없다 */
    DUPLICATE_MEMBER(HttpStatus.CONFLICT, "이미 사용 중인 이메일 또는 닉네임입니다.");

    private final HttpStatus status;
    private final String message;

    MemberErrorCode(HttpStatus status, String message) {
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
