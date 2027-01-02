package com.trendizm.backend.lookup.application.dto.command;

import java.util.List;

/**
 * 단어·출처로 의견을 쓴다. 같은 단어·출처의 문서가 있으면 거기에 붙이고, 없으면 문서를 만든다.
 * word·sourceUrl은 사용자가 입력한 그대로이고 서비스에서 정규화한다. 제목은 새 문서를 만들 때만 쓰고 없으면 null이다.
 * 썸네일은 받지 않는다. 문서를 만든 뒤 서버가 출처에서 받아 저장한다(MemeThumbnailService).
 * examples는 선택이다. null·빈 목록이면 예문이 없다. 검사와 공백 정리는 서비스에서 한다.
 */
public record CreateMemeInterpretationCommand(
        String word,
        Long userId,
        String meaning,
        String content,
        String sourceUrl,
        String title,
        List<String> examples
) {

    /** 예문을 넘기지 않는 호출. examples는 null(예문 없음) */
    public CreateMemeInterpretationCommand(
            String word, Long userId, String meaning, String content, String sourceUrl, String title) {
        this(word, userId, meaning, content, sourceUrl, title, null);
    }

    /** 출처 주소만 바꾼 명령. 리다이렉트로 옮겨 가는 주소로 바꿀 때 쓴다(MemeCreateServiceImpl) */
    public CreateMemeInterpretationCommand withSourceUrl(String sourceUrl) {
        return new CreateMemeInterpretationCommand(word, userId, meaning, content, sourceUrl, title, examples);
    }
}
