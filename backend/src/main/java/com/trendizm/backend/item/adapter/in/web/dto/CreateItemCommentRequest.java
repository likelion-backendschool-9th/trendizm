package com.trendizm.backend.item.adapter.in.web.dto;

import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.item.application.dto.command.CreateItemCommentCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 댓글 작성. parentId를 보내면 그 댓글에 다는 대댓글이다. 예: { "parentId": 3, "content": "..." }
 * itemId를 보내면 그 추천 아이템 댓글이다. 대댓글은 이 값과 상관없이 부모 댓글의 아이템을 따른다.
 * 내용은 제어 문자(NULL 문자 등, 줄바꿈·탭 제외)를 받지 않는다(TextPattern.NO_CONTROL).
 */
public record CreateItemCommentRequest(
        Long parentId,

        Long itemId,

        @NotBlank(message = "내용을 입력해 주세요.")
        @Size(max = 500, message = "댓글은 500자 이하여야 합니다.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "댓글에 쓸 수 없는 문자가 들어 있습니다.")
        String content
) {

    public CreateItemCommentCommand toCommand(Long questionId, Long userId) {
        return new CreateItemCommentCommand(questionId, parentId, userId, content.strip(), itemId);
    }
}
