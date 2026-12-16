package com.trendizm.backend.lookup.application.dto;

import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 밈 의견. 작성자 닉네임과 내 투표는 서비스에서 채운다: from(interpretation).withAuthor(...).withMyVote(...)
 * 댓글 수와 보는 사람 기준 값도 서비스에서 채운다: withCommentCount(...), withViewer(...)
 * mine은 보는 사람이 작성자인지, accusedByMe는 이미 신고했는지다(처리된 신고 포함). 로그인하지 않았으면 false
 * myVote는 "agree", "disagree", 또는 null(투표 안 함·비로그인)
 * examples는 사용 예문이다. 없으면 빈 배열
 */
public record LookupInterpretationResponse(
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

    public LookupInterpretationResponse {
        examples = examples == null ? List.of() : List.copyOf(examples);
    }

    /** 예문 없이 만드는 호출. examples는 빈 배열 */
    public LookupInterpretationResponse(
            Long id, Long memeId, Long userId, String authorNickname, String meaning, String content,
            int agreeCount, int disagreeCount, String myVote, long commentCount, boolean mine,
            boolean accusedByMe, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this(id, memeId, userId, authorNickname, meaning, content, List.of(), agreeCount, disagreeCount, myVote,
                commentCount, mine, accusedByMe, createdAt, updatedAt);
    }

    public static LookupInterpretationResponse from(MemeInterpretation interpretation) {
        return new LookupInterpretationResponse(
                interpretation.getId(),
                interpretation.getMemeId(),
                interpretation.getUserId(),
                null,
                interpretation.getMeaning(),
                interpretation.getContent(),
                interpretation.exampleLines(),
                interpretation.getAgreeCount(),
                interpretation.getDisagreeCount(),
                null,
                0,
                false,
                false,
                interpretation.getCreatedAt(),
                interpretation.getUpdatedAt());
    }

    /** 탈퇴했거나 없는 회원이면 "탈퇴한 회원" */
    public LookupInterpretationResponse withAuthor(String authorNickname) {
        return new LookupInterpretationResponse(id, memeId, userId, authorNickname, meaning, content, examples,
                agreeCount, disagreeCount, myVote, commentCount, mine, accusedByMe, createdAt, updatedAt);
    }

    public LookupInterpretationResponse withMyVote(String myVote) {
        return new LookupInterpretationResponse(id, memeId, userId, authorNickname, meaning, content, examples,
                agreeCount, disagreeCount, myVote, commentCount, mine, accusedByMe, createdAt, updatedAt);
    }

    /** 댓글 목록 API의 totalElements와 같은 수(대댓글은 세지 않는다) */
    public LookupInterpretationResponse withCommentCount(long commentCount) {
        return new LookupInterpretationResponse(id, memeId, userId, authorNickname, meaning, content, examples,
                agreeCount, disagreeCount, myVote, commentCount, mine, accusedByMe, createdAt, updatedAt);
    }

    public LookupInterpretationResponse withViewer(boolean mine, boolean accusedByMe) {
        return new LookupInterpretationResponse(id, memeId, userId, authorNickname, meaning, content, examples,
                agreeCount, disagreeCount, myVote, commentCount, mine, accusedByMe, createdAt, updatedAt);
    }
}
