package com.trendizm.backend.lookup.application.dto;

import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * 관리자 밈 등록 관리의 의견 한 줄. 사용자 목록과 달리 숨긴 의견도 담고, 지운 의견은 담지 않는다.
 * status는 "public" 또는 "hidden". aiReviewed는 공개 의견 중 신뢰도 상위 3개(AI가 검토하는 의견)만 true.
 * 작성자 닉네임과 aiReviewed는 서비스에서 채운다.
 */
public record AdminMemeInterpretationsResponse(
        Long id,
        String meaning,
        String content,
        String authorNickname,
        int agreeCount,
        int disagreeCount,
        String status,
        LocalDateTime createdAt,
        boolean aiReviewed
) {

    public static AdminMemeInterpretationsResponse from(MemeInterpretation interpretation) {
        return new AdminMemeInterpretationsResponse(
                interpretation.getId(),
                interpretation.getMeaning(),
                interpretation.getContent(),
                null,
                interpretation.getAgreeCount(),
                interpretation.getDisagreeCount(),
                interpretation.getStatus().name().toLowerCase(Locale.ROOT),
                interpretation.getCreatedAt(),
                false);
    }

    /** 탈퇴했거나 없는 회원이면 "탈퇴한 회원" */
    public AdminMemeInterpretationsResponse withAuthor(String authorNickname) {
        return new AdminMemeInterpretationsResponse(id, meaning, content, authorNickname, agreeCount, disagreeCount,
                status, createdAt, aiReviewed);
    }

    public AdminMemeInterpretationsResponse withAiReviewed(boolean aiReviewed) {
        return new AdminMemeInterpretationsResponse(id, meaning, content, authorNickname, agreeCount, disagreeCount,
                status, createdAt, aiReviewed);
    }
}
