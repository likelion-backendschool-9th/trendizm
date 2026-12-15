package com.trendizm.backend.save.application.dto;

/** 내가 저장한 수. 마이페이지 첫 화면의 활동 요약에 쓴다(숨겨지거나 지워진 대상도 목록에 남아 있어서 함께 센다) */
public record SavesMeCountResponse(long count) {
}
