package com.trendizm.backend.lookup.application.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * GET·POST /api/lookup/memes/{memeId}/interpretations 응답.
 * 의견 하나(GET /api/lookup/interpretations/{interpretationId})와 같은 값이다. 서비스가 LookupInterpretationResponse로 만든 뒤 of로 옮긴다.
 * 밈 의견.
 * mine은 보는 사람이 작성자인지, accusedByMe는 이미 신고했는지다(처리된 신고 포함). 로그인하지 않았으면 false
 * myVote는 "agree", "disagree", 또는 null(투표 안 함·비로그인)
 * examples는 사용 예문이다. 없으면 빈 배열
 */
public record LookupMemeInterpretationsResponse(
        Long id,
        Long memeId,
        Long userId,
        String authorNickname,
        String meaning,
        String content,
        List<String> examples,
        int agreeCount,
        int disagreeCount,
        String myVote,
        long commentCount,
        boolean mine,
        boolean accusedByMe,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    public static LookupMemeInterpretationsResponse of(LookupInterpretationResponse value) {
        return new LookupMemeInterpretationsResponse(value.id(), value.memeId(), value.userId(),
                value.authorNickname(), value.meaning(), value.content(), value.examples(), value.agreeCount(),
                value.disagreeCount(), value.myVote(), value.commentCount(), value.mine(), value.accusedByMe(),
                value.createdAt(), value.updatedAt());
    }
}
