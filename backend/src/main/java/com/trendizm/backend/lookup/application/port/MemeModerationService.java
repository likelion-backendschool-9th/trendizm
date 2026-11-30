package com.trendizm.backend.lookup.application.port;

import com.trendizm.backend.accuse.application.dto.AccuseDetailResponse;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.lookup.application.dto.MemeAccuseSummary;
import java.util.List;

/**
 * 관리자의 밈 단어·문서·의견·댓글 처리. 처리하면 그 대상의 처리 대기 신고를 닫는다(AccuseService.closeOpenAccuses).
 * 관리자 대시보드(admin 패키지)에서도 부를 수 있게 enum 대신 boolean을 받는다.
 */
public interface MemeModerationService {

    /**
     * 댓글·대댓글을 지운다. 작성자가 지울 때와 같이 행은 남기고 좋아요를 정리한 뒤 삭제 표시만 한다(화면에는 "삭제된 댓글").
     * 숨긴 의견·문서의 댓글도 지울 수 있다. reason(sexual, hate, ad, false_info, etc)은 작성자 알림
     * (MemeContentModeratedEvent)에 담는다. 사유가 잘못되면 MEME_INVALID_MODERATION_REASON,
     * 없거나 이미 삭제된 댓글이면 MEME_COMMENT_NOT_FOUND
     */
    void deleteComment(Long commentId, String reason);

    /**
     * 의견을 숨기거나(hidden = true) 숨김을 푼다(false). 숨길 때는 그 의견의 대기 신고를 닫는다.
     * 숨긴 문서의 의견도 바꿀 수 있다. 숨길 때는 reason이 필수이고, 실제로 숨겨지면 작성자 알림 이벤트를 발행한다
     * (숨김 해제 때 reason은 쓰지 않는다). 숨길 때 사유가 잘못되면 MEME_INVALID_MODERATION_REASON,
     * 없는 의견이면 MEME_INTERPRETATION_NOT_FOUND
     */
    void changeInterpretationVisibility(Long interpretationId, boolean hidden, String reason);

    /**
     * 단어 경고 걸기(status = "warned")·풀기("public"). 경고는 단어 단위라 같은 단어의 문서를 모두 바꾼다. 숨긴 문서는 그대로 둔다.
     * 경고를 걸 때는 그 단어 문서들의 대기 신고를 닫는다. word는 저장할 때와 같이 정규화해서 찾는다.
     * status가 그 밖의 값이면 MEME_INVALID_WORD_STATUS, 그 단어의 문서가 하나도 없으면 MEME_NOT_FOUND
     */
    void changeWordStatus(String word, String status);

    /**
     * 문서 하나를 숨기거나(hidden = true) 숨김을 푼다(false). 출처 자체가 유해할 때 쓴다. 숨길 때는 그 문서의 대기 신고를 닫는다.
     * 숨김을 풀 때 같은 단어에 경고 문서가 있으면 경고 상태로, 없으면 공개로 돌린다.
     * 숨길 때는 reason이 필수이고, 실제로 숨겨지면 문서를 처음 만든 회원에게 보낼 알림 이벤트를 발행한다.
     * 숨길 때 사유가 잘못되면 MEME_INVALID_MODERATION_REASON, 없는 문서면 MEME_NOT_FOUND
     */
    void changeMemeVisibility(Long memeId, boolean hidden, String reason);

    /**
     * 관리자 신고 목록. type(memes, interpretations, comments)의 처리 대기 신고가 있는 대상을 신고 수가 많은 순으로,
     * 대상이 속한 문서 정보를 붙여 준다. 숨김·경고·삭제된 대상도 대기 신고가 있으면 나온다.
     * type이 그 밖의 값이면 MEME_INVALID_ACCUSE_TYPE
     */
    PageResponse<MemeAccuseSummary> getAccusedTargets(String type, int page, int size);

    /** 대상 하나의 처리 대기 신고(신고한 회원 id, 사유, 내용)를 오래된 순으로. 없으면 빈 목록. type이 잘못되면 MEME_INVALID_ACCUSE_TYPE */
    List<AccuseDetailResponse> getOpenAccuses(String type, Long targetId);

    /**
     * 신고 기각. 대상의 상태는 그대로 두고 처리 대기 신고만 닫는다. 그 뒤 들어오는 신고는 다시 0부터 센다.
     * type이 잘못되면 MEME_INVALID_ACCUSE_TYPE, 대기 신고가 없으면 MEME_ACCUSE_NOT_FOUND
     */
    void dismissAccuses(String type, Long targetId);
}
