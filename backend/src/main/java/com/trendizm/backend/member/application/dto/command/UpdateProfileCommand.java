package com.trendizm.backend.member.application.dto.command;

/** 내 정보 수정. null인 항목은 바꾸지 않는다 */
public record UpdateProfileCommand(String nickname, Boolean notificationEnabled, Boolean marketingAgreed) {
}
