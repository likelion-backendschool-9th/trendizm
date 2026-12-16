package com.trendizm.backend.item.application.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 댓글 수정(PATCH /api/items/comments/{commentId}) 응답. 댓글이면 replies에 대댓글이 오래된 순으로 들어 있고, 대댓글이면 replies는 비어 있다.
 * itemId·itemTitle은 추천 아이템 댓글일 때만 있다.
 * likedByMe는 보는 사람이 공감했는지, mine은 보는 사람이 작성자인지, accusedByMe는 보는 사람이 이미 신고했는지다
 * (처리된 신고 포함). 로그인하지 않았으면 모두 false.
 * deleted가 true면 삭제된 댓글(살아 있는 대댓글이 있어 남긴 것)이라 content·authorNickname은 null이고,
 * 공감·mine·accusedByMe는 0·false다. updatedAt이 createdAt과 다르면 수정한 댓글이다.
 * blocked가 true면 보는 사람이 차단한 회원의 댓글이라 content·authorNickname은 null이고 공감 정보도 비운다
 * (자리는 남겨서 그 아래 다른 사람의 답글 흐름이 끊기지 않게 한다).
 * 댓글 목록과 같은 값이라 서비스가 ItemCommentsResponse로 만든 뒤 of로 옮긴다.
 */
public record ItemsCommentResponse(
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
        List<ItemsCommentResponse> replies
) {

    public static ItemsCommentResponse of(ItemCommentsResponse value) {
        return new ItemsCommentResponse(value.id(), value.parentId(), value.itemId(), value.itemTitle(),
                value.content(), value.authorNickname(),
                value.likeCount(), value.likedByMe(), value.mine(), value.accusedByMe(), value.deleted(),
                value.blocked(), value.createdAt(), value.updatedAt(),
                value.replies().stream().map(ItemsCommentResponse::of).toList());
    }
}
