package com.trendizm.backend.lookup.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 관리자 댓글 삭제. 예: { "reason": "hate" }. 사유(sexual, hate, ad, false_info, etc)는 작성자 알림에 쓴다 */
public record DeleteCommentRequest(
        @NotBlank(message = "삭제 사유를 보내 주세요.")
        @Size(max = 30, message = "사유는 sexual, hate, ad, false_info, etc 중 하나여야 합니다.")
        String reason
) {
}
