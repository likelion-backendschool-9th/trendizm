package com.trendizm.backend.chat.domain.enums;

import java.util.Locale;

/** 메시지를 쓴 쪽. 회원의 질문(USER)과 AI의 답변(ASSISTANT) */
public enum ChatRole {
    USER,
    ASSISTANT;

    /** 응답에 내보내는 이름. 예: "user", "assistant" */
    public String slug() {
        return name().toLowerCase(Locale.ROOT);
    }
}
