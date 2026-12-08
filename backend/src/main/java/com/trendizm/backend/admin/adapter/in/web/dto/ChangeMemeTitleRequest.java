package com.trendizm.backend.admin.adapter.in.web.dto;

import com.trendizm.backend.global.validation.TextPattern;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 관리자 밈 문서의 출처 제목 변경. 비우면 제목 없음.
 * 길이와 제어 문자 규칙은 의견 작성(CreateMemeInterpretationRequest.title)과 같다.
 * 예: { "title": "알잘딱깔센 원본" }
 */
public record ChangeMemeTitleRequest(
        @Size(max = 255, message = "출처 제목은 255자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "출처 제목에 쓸 수 없는 문자가 들어 있습니다.")
        String title
) {
}
