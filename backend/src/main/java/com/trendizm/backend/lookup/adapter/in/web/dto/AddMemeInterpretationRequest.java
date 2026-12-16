package com.trendizm.backend.lookup.adapter.in.web.dto;

import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.lookup.application.dto.command.AddMemeInterpretationCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 이미 있는 문서에 의견 작성. 예: { "meaning": "알아서 잘 딱 깔끔하고 센스 있게", "content": "...", "examples": ["예문"] }
 * 글 검증 규칙은 TextPattern을 따른다(보이는 글자 필수, 제어 문자 금지).
 * examples는 선택이다. 최대 3개, 하나당 50자. 없으면 빼거나 빈 배열로 보낸다. 검사와 공백 정리는 서비스에서 한다.
 */
public record AddMemeInterpretationRequest(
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

    public AddMemeInterpretationCommand toCommand(Long memeId, Long userId) {
        return new AddMemeInterpretationCommand(memeId, userId, meaning.strip(), content.strip(), examples);
    }
}
