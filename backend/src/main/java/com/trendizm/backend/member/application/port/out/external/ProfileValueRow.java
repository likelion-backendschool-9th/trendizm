package com.trendizm.backend.member.application.port.out.external;

/** 회원 한 명의 항목 하나의 값 (UserProfileValueRepository.findProfileValues) */
public record ProfileValueRow(Long userId, String attribute, String value) {
}
