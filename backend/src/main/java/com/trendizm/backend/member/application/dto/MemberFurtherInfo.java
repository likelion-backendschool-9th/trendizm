package com.trendizm.backend.member.application.dto;

import java.util.List;

/**
 * 사용자화 정보 질문 전체와 내가 고른 선택지 (GET·PUT /api/members/me/further).
 * @param selectedOptionIds 내가 고른 선택지 id. 아직 답하지 않았으면 빈 목록
 */
public record MemberFurtherInfo(List<FurtherQuestionInfo> questions, List<Long> selectedOptionIds) {
}
