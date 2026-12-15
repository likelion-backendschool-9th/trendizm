package com.trendizm.backend.member.application.dto;

import java.util.List;

/**
 * 사용자화 정보 질문 하나와 선택지들 (#142). 화면은 이 순서대로 한 장에 하나씩 묻는다.
 * @param code     질문 이름. 예: "ageGroup"
 * @param multiple true면 여러 개, false면 하나만 고른다
 * @param min      화면에서 "다음"을 누르려면 골라야 하는 최소 개수(건너뛰기는 언제든 할 수 있다)
 */
public record FurtherQuestionResponse(String code, String title, String hint, boolean multiple, int min,
                                  List<FurtherOptionResponse> options) {
}
