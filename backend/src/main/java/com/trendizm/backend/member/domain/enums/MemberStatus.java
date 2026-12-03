package com.trendizm.backend.member.domain.enums;

/**
 * 회원 이용 상태. users.status에 이름 그대로 저장한다.
 * 정지·해제는 관리자 회원 관리(MemberAdminService)가 하고, 정지 회원의 로그인·재발급은 auth가 막는다.
 */
public enum MemberStatus {
    /** 활성 */
    ACTIVE,
    /** 이용 제한 */
    SUSPENDED
}
