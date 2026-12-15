package com.trendizm.backend.item.adapter.in.web.dto;

import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.item.application.dto.command.UpdateItemCommentCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 내 댓글 수정. 예: { "content": "고친 내용" }. 검사 규칙은 작성(CreateItemCommentRequest)과 같다 */
public record UpdateItemCommentRequest(
        @NotBlank(message = "내용을 입력해 주세요.")
        @Size(max = 500, message = "댓글은 500자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "댓글에 쓸 수 없는 문자가 들어 있습니다.")
        String content
) {

    public UpdateItemCommentCommand toCommand(Long commentId, Long userId) {
        return new UpdateItemCommentCommand(commentId, userId, content.strip());
    }
}
