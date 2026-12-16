package com.trendizm.backend.lookup.application.dto.command;

import java.util.List;

/**
 * 내 의견 수정. examples는 선택이다.
 * null·빈 목록이면 예문을 모두 지운다(빈 배열로 지우기와 같다).
 */
public record UpdateMemeInterpretationCommand(
        Long interpretationId, Long userId, String meaning, String content, List<String> examples) {

    /** 예문을 넘기지 않는 호출. examples는 null이라 예문을 지운다 */
    public UpdateMemeInterpretationCommand(Long interpretationId, Long userId, String meaning, String content) {
        this(interpretationId, userId, meaning, content, null);
    }
}
