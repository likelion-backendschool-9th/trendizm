package com.trendizm.backend.lookup.application.port;

/**
 * 관리자의 밈 의견·댓글 처리. 처리하면 그 대상의 처리 대기 신고를 닫는다(AccuseService.closeOpenAccuses).
 * 관리자 대시보드(admin 패키지)에서도 부를 수 있게 enum 대신 boolean을 받는다.
 */
public interface MemeModerationService {

    /**
     * 댓글·대댓글을 지운다. 작성자가 지울 때와 같이 행은 남기고 좋아요를 정리한 뒤 삭제 표시만 한다(화면에는 "삭제된 댓글").
     * 숨긴 의견·문서의 댓글도 지울 수 있다. 없거나 이미 삭제된 댓글이면 MEME_COMMENT_NOT_FOUND
     */
    void deleteComment(Long commentId);

    /**
     * 의견을 숨기거나(hidden = true) 숨김을 푼다(false). 숨길 때는 그 의견의 대기 신고를 닫는다.
     * 숨긴 문서의 의견도 바꿀 수 있다. 없는 의견이면 MEME_INTERPRETATION_NOT_FOUND
     */
    void changeInterpretationVisibility(Long interpretationId, boolean hidden);
}
