package com.trendizm.backend.lookup.application.dto.command;

import java.util.List;

/** 이미 있는 문서(목록에서 고른 문서)에 의견을 쓴다. examples는 선택이고, null·빈 목록이면 예문이 없다 */
public record AddMemeInterpretationCommand(
        Long memeId, Long userId, String meaning, String content, List<String> examples) {

    /** 예문을 넘기지 않는 호출. examples는 null(예문 없음) */
    public AddMemeInterpretationCommand(Long memeId, Long userId, String meaning, String content) {
        this(memeId, userId, meaning, content, null);
    }
}
