package com.trendizm.backend.lookup.adapter.in.web.dto;

import com.trendizm.backend.global.validation.TextPattern;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 관리자 단어 경고 걸기·풀기. 예: { "word": "알잘딱깔센", "status": "warned" }, 풀 때는 "public".
 * 단어에 /, ?, 공백, 이모지 등이 들어갈 수 있어서 주소 경로 대신 본문으로 받는다
 */
public record ChangeWordStatusRequest(
        @NotBlank(message = "단어를 입력해 주세요.")
        @Size(max = 100, message = "단어는 100자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "단어에 쓸 수 없는 문자가 들어 있습니다.")
        String word,

        @NotBlank(message = "상태(public, warned)를 보내 주세요.")
        String status
) {
}
