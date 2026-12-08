package com.trendizm.backend.admin.adapter.in.web.dto;

import com.trendizm.backend.global.validation.TextPattern;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 관리자 밈 문서의 출처 제목 변경. 빈 문자열이면 제목 없음.
 * title이 빠진 본문({})은 400으로 막는다. 화면 실수로 제목이 조용히 지워지지 않게, 지울 때는 ""를 보낸다.
 * 길이와 제어 문자 규칙은 의견 작성(CreateMemeInterpretationRequest.title)과 같다.
 * 예: { "title": "알잘딱깔센 원본" }
 */
public record ChangeMemeTitleRequest(
        @NotNull(message = "출처 제목을 보내 주세요. 지우려면 빈 문자열을 보냅니다.")
        @Size(max = 255, message = "출처 제목은 255자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "출처 제목에 쓸 수 없는 문자가 들어 있습니다.")
        String title
) {
}
