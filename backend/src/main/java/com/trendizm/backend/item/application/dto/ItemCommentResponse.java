package com.trendizm.backend.item.application.dto;

import com.trendizm.backend.item.domain.entity.ItemComment;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 댓글 하나. 댓글이면 replies에 대댓글이 오래된 순으로 들어 있고, 대댓글이면 replies는 비어 있다.
 * likedByMe는 보는 사람이 공감했는지, mine은 보는 사람이 작성자인지, accusedByMe는 보는 사람이 이미 신고했는지다
 * (처리된 신고 포함). 로그인하지 않았으면 모두 false.
 * deleted가 true면 관리자가 지운 댓글(살아 있는 대댓글이 있어 남긴 것)이라 content·authorNickname은 null이고,
 * 공감은 0, mine·accusedByMe는 false다.
 * 작성자 닉네임과 공감 정보는 서비스에서 채운다: from(comment).withAuthor(...).withLikes(...).withViewer(...).withReplies(...)
 * 지운 댓글이면 withAuthor·withLikes·withViewer는 아무것도 채우지 않는다.
 */
public record ItemCommentResponse(
        Long id,
        Long parentId,
        String content,
        String authorNickname,
        long likeCount,
        boolean likedByMe,
        boolean mine,
        boolean accusedByMe,
        LocalDateTime createdAt,
        boolean deleted,
        List<ItemCommentResponse> replies
) {

    public static ItemCommentResponse from(ItemComment comment) {
        return new ItemCommentResponse(comment.getId(), comment.getParentId(),
                comment.isDeleted() ? null : comment.getContent(),
                null, 0, false, false, false, comment.getCreatedAt(), comment.isDeleted(), List.of());
    }

    public ItemCommentResponse withAuthor(String authorNickname) {
        if (deleted) {
            return this;
        }
        return new ItemCommentResponse(id, parentId, content, authorNickname, likeCount, likedByMe, mine, accusedByMe,
                createdAt, deleted, replies);
    }

    public ItemCommentResponse withLikes(long likeCount, boolean likedByMe) {
        if (deleted) {
            return this;
        }
        return new ItemCommentResponse(id, parentId, content, authorNickname, likeCount, likedByMe, mine, accusedByMe,
                createdAt, deleted, replies);
    }

    public ItemCommentResponse withViewer(boolean mine, boolean accusedByMe) {
        if (deleted) {
            return this;
        }
        return new ItemCommentResponse(id, parentId, content, authorNickname, likeCount, likedByMe, mine, accusedByMe,
                createdAt, deleted, replies);
    }

    public ItemCommentResponse withReplies(List<ItemCommentResponse> replies) {
        return new ItemCommentResponse(id, parentId, content, authorNickname, likeCount, likedByMe, mine, accusedByMe,
                createdAt, deleted, List.copyOf(replies));
    }
}
