package com.trendizm.backend.lookup.application.port.in.lib;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.CommonErrorCode;
import com.trendizm.backend.global.error.ErrorResponse;
import com.trendizm.backend.global.validation.TextPattern;
import java.util.ArrayList;
import java.util.List;

/**
 * 밈 의견 예문. 최대 3개, 하나당 50자 이하. 앞뒤 공백을 지운 뒤 보이는 글자가 없는 예문은 버린다(TextPattern.HAS_VISIBLE).
 * 예문 안 줄바꿈은 저장 구분자와 겹치므로 받지 않고, 제어 문자는 TextPattern.NO_CONTROL로 막는다.
 * 없으면 빈 목록이다(저장할 때는 null).
 */
public final class MemeInterpretationExamples {

    public static final int MAX_COUNT = 3;

    public static final int MAX_LENGTH = 50;

    private MemeInterpretationExamples() {
    }

    /** null·빈 목록·보이는 글자가 없는 예문만 있으면 빈 목록. 규칙을 어기면 INVALID_INPUT(field examples) */
    public static List<String> normalize(List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        List<String> cleaned = new ArrayList<>();
        for (String example : raw) {
            if (example == null) {
                continue;
            }
            String stripped = example.strip();
            // 뜻·내용과 같은 기준으로, 보이는 글자가 없는 예문(공백, 폭 없는 공백, 한글 채움 문자 등)은 버린다
            if (!stripped.matches(TextPattern.HAS_VISIBLE)) {
                continue;
            }
            if (example.indexOf('\n') >= 0 || example.indexOf('\r') >= 0) {
                reject("예문에는 줄바꿈을 넣을 수 없습니다.");
            }
            if (!stripped.matches(TextPattern.NO_CONTROL)) {
                reject("예문에 쓸 수 없는 문자가 들어 있습니다.");
            }
            if (stripped.length() > MAX_LENGTH) {
                reject("예문은 50자 이하여야 합니다.");
            }
            cleaned.add(stripped);
            // 넘치는 순간 거절한다. 목록이 길어도 끝까지 검사하지 않는다
            if (cleaned.size() > MAX_COUNT) {
                reject("예문은 3개까지 적을 수 있습니다.");
            }
        }
        return List.copyOf(cleaned);
    }

    private static void reject(String message) {
        throw new BusinessException(CommonErrorCode.INVALID_INPUT,
                List.of(new ErrorResponse.FieldError("examples", message)));
    }
}
