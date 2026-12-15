package com.trendizm.backend.lookup.application.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * PATCH /api/lookup/comments/{commentId} 응답.
 * 댓글 목록(GET /api/lookup/interpretations/{interpretationId}/comments)의 한 줄과 같은 값이다.
 * 서비스가 LookupInterpretationCommentsResponse로 만든 뒤 of로 옮긴다.
 * 댓글 하나. 댓글이면 replies에 대댓글이 오래된 순으로 들어 있고, 대댓글이면 replies는 비어 있다.
 * deleted가 true면 삭제된 댓글(살아 있는 대댓글이 있어 남긴 것)이라 userId·authorNickname·content는 null이고 좋아요는 0이다.
 * likedByMe는 보는 사람이 좋아요했는지, mine은 보는 사람이 작성자인지, accusedByMe는 이미 신고했는지다(처리된 신고 포함).
 * 로그인하지 않았으면 모두 false.
 */
public record LookupCommentResponse(
        Long id,
        Long parentId,
        Long userId,
        String authorNickname,
        String content,
        long likeCount,
        boolean likedByMe,
        boolean mine,
        boolean accusedByMe,
        boolean deleted,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<LookupCommentResponse> replies
) {

    public static LookupCommentResponse of(LookupInterpretationCommentsResponse value) {
        return new LookupCommentResponse(value.id(), value.parentId(), value.userId(), value.authorNickname(),
                value.content(), value.likeCount(), value.likedByMe(), value.mine(), value.accusedByMe(),
                value.deleted(), value.createdAt(), value.updatedAt(),
                value.replies().stream().map(LookupCommentResponse::of).toList());
    }
}
