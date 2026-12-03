package com.trendizm.backend.member.domain.enums;

/**
 * users.status의 값. 이용 제한 판단에는 쓰지 않는다(항상 ACTIVE). 기간이 끝나도 저절로 풀리지 않아 member_sanctions와 어긋나기 때문이다.
 * 이용 제한은 MemberSanction을 본다.
 */
public enum MemberStatus {
    /** 활성 */
    ACTIVE,
    /** 쓰지 않는다 */
    SUSPENDED
}
