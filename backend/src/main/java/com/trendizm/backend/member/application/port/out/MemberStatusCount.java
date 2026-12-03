package com.trendizm.backend.member.application.port.out;

import com.trendizm.backend.member.domain.enums.MemberStatus;

/** 상태별 회원 수 (묶음 조회 결과) */
public record MemberStatusCount(MemberStatus status, long count) {
}
