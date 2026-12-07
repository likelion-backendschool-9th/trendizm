package com.trendizm.backend.aianalysis.domain.enums;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * AI가 부적절하다고 본 이유. 관리자가 같은 기준으로 보도록 신고 사유(accuse의 AccuseReason)와 같은 값을 쓴다.
 * aianalysis는 다른 도메인의 enum을 참조할 수 없어 값을 적어 둔다. 요청·응답·지시문에는 slug(소문자)로 쓴다
 */
public enum AiAnalysisReason {

    SEXUAL("선정적"),
    HATE("혐오·비하"),
    AD("광고"),
    FALSE_INFO("허위 정보"),
    ETC("기타");

    private final String label;

    AiAnalysisReason(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public String slug() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<AiAnalysisReason> fromSlug(String slug) {
        if (slug == null) {
            return Optional.empty();
        }
        String normalized = slug.strip().toUpperCase(Locale.ROOT);
        return Arrays.stream(values()).filter(reason -> reason.name().equals(normalized)).findFirst();
    }
}
