package com.trendizm.backend.item.application.dto;

import com.trendizm.backend.item.domain.entity.ItemComment;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 댓글 하나. 댓글이면 replies에 대댓글이 오래된 순으로 들어 있고, 대댓글이면 replies는 비어 있다.
 * itemId·itemTitle은 추천 아이템 댓글일 때만 있다. 목록에 들어온 댓글만 이름을 담으므로, 열람하지 않은 아이템 이름은 나가지 않는다.
 * likedByMe는 보는 사람이 공감했는지, mine은 보는 사람이 작성자인지, accusedByMe는 보는 사람이 이미 신고했는지다
 * (처리된 신고 포함). 로그인하지 않았으면 모두 false.
 * deleted가 true면 삭제된 댓글(살아 있는 대댓글이 있어 남긴 것)이라 content·authorNickname은 null이고,
 * 공감·mine·accusedByMe는 0·false다. updatedAt이 createdAt과 다르면 수정한 댓글이다.
 * blocked가 true면 보는 사람이 차단한 회원의 댓글이라 content·authorNickname은 null이고 공감 정보도 비운다
 * (자리는 남겨서 그 아래 다른 사람의 답글 흐름이 끊기지 않게 한다).
 * 작성자 닉네임과 공감 정보는 서비스에서 채운다: from(comment).withItemTitle(...).withAuthor(...).withLikes(...).withViewer(...).withReplies(...)
 */
public record ItemCommentsResponse(
        Long id,
        Long parentId,
        Long itemId,
        String itemTitle,
        String content,
        String authorNickname,
        long likeCount,
        boolean likedByMe,
        boolean mine,
        boolean accusedByMe,
        boolean deleted,
        boolean blocked,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<ItemCommentsResponse> replies
) {

    public static ItemCommentsResponse from(ItemComment comment) {
        boolean deleted = comment.isDeleted();
        return new ItemCommentsResponse(comment.getId(), comment.getParentId(), comment.getItemId(), null,
                deleted ? null : comment.getContent(),
                null, 0, false, false, false, deleted, false, comment.getCreatedAt(), comment.getUpdatedAt(), List.of());
    }

    public ItemCommentsResponse withItemTitle(String itemTitle) {
        return new ItemCommentsResponse(id, parentId, itemId, itemTitle, content, authorNickname, likeCount, likedByMe,
                mine, accusedByMe, deleted, blocked, createdAt, updatedAt, replies);
    }

    public ItemCommentsResponse withAuthor(String authorNickname) {
        if (deleted) {
            return this;
        }
        return new ItemCommentsResponse(id, parentId, itemId, itemTitle, content, authorNickname, likeCount, likedByMe,
                mine, accusedByMe, deleted, blocked, createdAt, updatedAt, replies);
    }

    public ItemCommentsResponse withLikes(long likeCount, boolean likedByMe) {
        if (deleted) {
            return this;
        }
        return new ItemCommentsResponse(id, parentId, itemId, itemTitle, content, authorNickname, likeCount, likedByMe,
                mine, accusedByMe, deleted, blocked, createdAt, updatedAt, replies);
    }

    public ItemCommentsResponse withViewer(boolean mine, boolean accusedByMe) {
        if (deleted) {
            return this;
        }
        return new ItemCommentsResponse(id, parentId, itemId, itemTitle, content, authorNickname, likeCount, likedByMe,
                mine, accusedByMe, deleted, blocked, createdAt, updatedAt, replies);
    }

    public ItemCommentsResponse withReplies(List<ItemCommentsResponse> replies) {
        return new ItemCommentsResponse(id, parentId, itemId, itemTitle, content, authorNickname, likeCount, likedByMe,
                mine, accusedByMe, deleted, blocked, createdAt, updatedAt, List.copyOf(replies));
    }

    /** 보는 사람이 차단한 회원의 댓글로 가린다. 삭제된 댓글은 그대로 둔다 */
    public ItemCommentsResponse hideBlockedAuthor() {
        if (deleted) {
            return this;
        }
        return new ItemCommentsResponse(id, parentId, itemId, itemTitle, null, null, 0, false, false, false,
                false, true, createdAt, updatedAt, replies);
    }
}
