package com.trendizm.backend.lookup.application.dto;

import com.trendizm.backend.lookup.domain.entity.MemeComment;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 댓글 하나. 댓글이면 replies에 대댓글이 오래된 순으로 들어 있고, 대댓글이면 replies는 비어 있다.
 * deleted가 true면 삭제된 댓글(살아 있는 대댓글이 있어 남긴 것)이라 userId·authorNickname·content는 null이고 좋아요는 0이다.
 * likedByMe는 보는 사람이 좋아요했는지, mine은 보는 사람이 작성자인지, accusedByMe는 이미 신고했는지다(처리된 신고 포함).
 * 로그인하지 않았으면 모두 false.
 * 작성자 닉네임과 좋아요 정보는 서비스에서 채운다: from(comment).withAuthor(...).withLikes(...).withViewer(...).withReplies(...)
 */
public record LookupInterpretationCommentsResponse(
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
        List<LookupInterpretationCommentsResponse> replies
) {

    public static LookupInterpretationCommentsResponse from(MemeComment comment) {
        if (comment.isDeleted()) {
            return new LookupInterpretationCommentsResponse(comment.getId(), comment.getParentId(), null, null, null,
                    0, false, false, false, true, comment.getCreatedAt(), comment.getUpdatedAt(), List.of());
        }
        return new LookupInterpretationCommentsResponse(comment.getId(), comment.getParentId(), comment.getUserId(), null,
                comment.getContent(), 0, false, false, false, false, comment.getCreatedAt(), comment.getUpdatedAt(), List.of());
    }

    /** 삭제된 댓글이면 바꾸지 않는다 */
    public LookupInterpretationCommentsResponse withAuthor(String authorNickname) {
        if (deleted) {
            return this;
        }
        return new LookupInterpretationCommentsResponse(id, parentId, userId, authorNickname, content, likeCount,
                likedByMe, mine, accusedByMe, deleted, createdAt, updatedAt, replies);
    }

    /** 삭제된 댓글이면 바꾸지 않는다 */
    public LookupInterpretationCommentsResponse withLikes(long likeCount, boolean likedByMe) {
        if (deleted) {
            return this;
        }
        return new LookupInterpretationCommentsResponse(id, parentId, userId, authorNickname, content, likeCount,
                likedByMe, mine, accusedByMe, deleted, createdAt, updatedAt, replies);
    }

    /** 삭제된 댓글이면 바꾸지 않는다 */
    public LookupInterpretationCommentsResponse withViewer(boolean mine, boolean accusedByMe) {
        if (deleted) {
            return this;
        }
        return new LookupInterpretationCommentsResponse(id, parentId, userId, authorNickname, content, likeCount,
                likedByMe, mine, accusedByMe, deleted, createdAt, updatedAt, replies);
    }

    public LookupInterpretationCommentsResponse withReplies(List<LookupInterpretationCommentsResponse> replies) {
        return new LookupInterpretationCommentsResponse(id, parentId, userId, authorNickname, content, likeCount,
                likedByMe, mine, accusedByMe, deleted, createdAt, updatedAt, List.copyOf(replies));
    }
}
