package com.trendizm.backend.item.application.port;

import com.trendizm.backend.accuse.application.dto.ItemAccusesResponse;
import com.trendizm.backend.accuse.application.dto.ItemsCommentAccusesResponse;
import com.trendizm.backend.accuse.application.dto.ItemsRecommendationAccusesResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemAccuseCommand;

/**
 * 트렌드 아이템 질문 글·추천 아이템·댓글 신고. 대상을 확인한 뒤 신고 저장은 accuse 도메인(AccuseService)에 맡긴다.
 * 자기 글·사유·내용 검사와 중복 신고(ACCUSE_OWN_TARGET, ACCUSE_ALREADY_EXISTS 등)는 AccuseService의 규칙을 따른다.
 * 관리자가 숨긴 질문 글과, 그 글의 추천 아이템·댓글은 없는 대상으로 본다
 */
public interface ItemAccuseService {

    /** 공개 질문 글을 신고한다. 없거나 숨김이면 ITEM_QUESTION_NOT_FOUND. 질문한 회원은 신고할 수 없다 */
    ItemAccusesResponse accuseQuestion(CreateItemAccuseCommand command);

    /**
     * 추천 아이템을 신고한다. 없거나 숨겼거나, 숨긴 질문 글의 아이템이면 ITEM_RECOMMENDATION_NOT_FOUND.
     * 잠금 해제한 회원만 신고할 수 있고(내용을 보지 않고 신고하지 못하게), 아니면 ITEM_ACCUSE_NOT_UNLOCKED.
     * 등록한 회원은 신고할 수 없다(ACCUSE_OWN_TARGET)
     */
    ItemsRecommendationAccusesResponse accuseRecommendation(CreateItemAccuseCommand command);

    /** 댓글·대댓글을 신고한다. 없거나 삭제됐거나 숨긴 질문 글의 댓글이면 ITEM_COMMENT_NOT_FOUND. 댓글 작성자는 신고할 수 없다 */
    ItemsCommentAccusesResponse accuseComment(CreateItemAccuseCommand command);
}
