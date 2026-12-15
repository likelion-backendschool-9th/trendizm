package com.trendizm.backend.lookup.adapter.in.web.dto;

import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.lookup.application.dto.command.UpdateMemeInterpretationCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 내 의견 수정. 예: { "meaning": "알아서 잘 딱 깔끔하고 센스 있게", "content": "..." }
 * 글 검증 규칙은 의견을 쓸 때(AddMemeInterpretationRequest)와 같다.
 */
public record UpdateMemeInterpretationRequest(
        @NotBlank(message = "뜻을 입력해 주세요.")
        @Pattern(regexp = TextPattern.HAS_VISIBLE, message = "뜻을 입력해 주세요.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "뜻에 쓸 수 없는 문자가 들어 있습니다.")
        @Size(max = 100, message = "뜻은 100자 이하여야 합니다.")
        String meaning,

        @NotBlank(message = "내용을 입력해 주세요.")
        @Pattern(regexp = TextPattern.HAS_VISIBLE, message = "내용을 입력해 주세요.")
        @Pattern(regexp = TextPattern.NO_CONTROL, message = "내용에 쓸 수 없는 문자가 들어 있습니다.")
        @Size(max = 5000, message = "내용은 5000자 이하여야 합니다.")
        String content
) {

    public UpdateMemeInterpretationCommand toCommand(Long interpretationId, Long userId) {
        return new UpdateMemeInterpretationCommand(interpretationId, userId, meaning.strip(), content.strip());
    }
}
