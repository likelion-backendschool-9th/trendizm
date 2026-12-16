package com.trendizm.backend.lookup.adapter.in.web.dto;

import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.lookup.application.dto.command.UpdateMemeInterpretationCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 내 의견 수정. 예: { "meaning": "알아서 잘 딱 깔끔하고 센스 있게", "content": "...", "examples": ["예문"] }
 * 글 검증 규칙은 의견을 쓸 때(AddMemeInterpretationRequest)와 같다.
 * examples를 빈 배열로 보내면 예문을 모두 지운다. 빼면 null이라 역시 지운다. 검사와 공백 정리는 서비스에서 한다.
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
        String content,

        List<String> examples
) {

    public UpdateMemeInterpretationCommand toCommand(Long interpretationId, Long userId) {
        return new UpdateMemeInterpretationCommand(
                interpretationId, userId, meaning.strip(), content.strip(), examples);
    }
}
