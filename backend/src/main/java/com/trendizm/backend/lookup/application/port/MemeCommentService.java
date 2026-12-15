package com.trendizm.backend.lookup.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.LookupCommentResponse;
import com.trendizm.backend.lookup.application.dto.LookupInterpretationCommentsResponse;
import com.trendizm.backend.lookup.application.dto.command.CreateMemeCommentCommand;
import com.trendizm.backend.lookup.application.dto.command.UpdateMemeCommentCommand;

/** 밈 의견의 댓글·대댓글과 댓글 좋아요 */
public interface MemeCommentService {

    /**
     * 댓글 목록 (최신순). 댓글마다 대댓글을 오래된 순으로 함께 담는다. page·size는 댓글(대댓글 제외) 기준.
     * 삭제된 대댓글은 빼고, 삭제된 댓글은 살아 있는 대댓글이 있을 때만 deleted=true로 넣는다.
     * viewerId는 로그인한 사용자 id(likedByMe 표시용)이고 비로그인이면 null.
     * 의견이 없거나 문서가 숨김이면 MEME_INTERPRETATION_NOT_FOUND
     */
    PageResponse<LookupInterpretationCommentsResponse> getComments(Long interpretationId, Long viewerId, int page, int size);

    /**
     * getComments를 이어서 받는다("더 보기"). beforeId보다 오래된 댓글을 최신순으로 size개 준다.
     * 페이지 번호로 이어 받으면 그사이 앞쪽 댓글이 지워졌을 때 댓글 하나를 건너뛴다.
     * page는 0이고, totalElements·totalPages는 남은 댓글이 아니라 전체 댓글 기준이다
     */
    PageResponse<LookupInterpretationCommentsResponse> getCommentsBefore(Long interpretationId, Long viewerId, Long beforeId, int size);

    /**
     * 댓글을 쓴다. 대댓글은 같은 의견의 삭제되지 않은 댓글에만 달 수 있다(대댓글에 답글 불가). 아니면 MEME_INVALID_PARENT_COMMENT.
     * 의견이 없거나 문서가 숨김이면 MEME_INTERPRETATION_NOT_FOUND
     */
    LookupInterpretationCommentsResponse createComment(CreateMemeCommentCommand command);

    /** 내 댓글을 고친다. 없거나 삭제된 댓글이면 MEME_COMMENT_NOT_FOUND, 남의 댓글이면 MEME_COMMENT_FORBIDDEN */
    LookupCommentResponse updateComment(UpdateMemeCommentCommand command);

    /**
     * 내 댓글을 지운다. 댓글·대댓글 모두 행은 남기고 삭제 표시만 한다(논리 삭제). 그 댓글의 좋아요는 지운다.
     * 없거나 삭제된 댓글이면 MEME_COMMENT_NOT_FOUND, 남의 댓글이면 MEME_COMMENT_FORBIDDEN
     */
    void deleteComment(Long commentId, Long userId);

    /** 이미 좋아요했으면 아무것도 하지 않는다. 없거나 삭제된 댓글이면 MEME_COMMENT_NOT_FOUND */
    void likeComment(Long commentId, Long userId);

    /** 좋아요하지 않았으면 아무것도 하지 않는다 */
    void unlikeComment(Long commentId, Long userId);

    /** 회원이 쓴 밈 댓글 수(대댓글 포함, 삭제한 댓글 제외). 마이페이지 활동 요약(사용자 화면용, 관리자 활동 수와 따로 둔다) */
    long countComments(Long userId);
}
