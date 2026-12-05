package com.trendizm.backend.member.application.port.out;

/** 항목 하나의 값 하나를 고른 회원 수 (UserProfileValueRepository.countProfileValues) */
public record ProfileValueCount(String attribute, String value, long count) {
}
