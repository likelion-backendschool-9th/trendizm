package com.trendizm.backend.item.application.port;

import com.trendizm.backend.item.application.dto.ItemResponse;
import com.trendizm.backend.item.application.dto.ItemsBlocksResponse;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.item.application.dto.ItemsCommentResponse;
import com.trendizm.backend.item.application.dto.ItemsRecommendationUnlockResponse;
import com.trendizm.backend.item.application.dto.ItemsResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemCommand;
import com.trendizm.backend.item.application.dto.ItemAdjacentResponse;
import com.trendizm.backend.item.application.dto.command.CreateItemCommentCommand;
import com.trendizm.backend.item.application.dto.command.CreateItemQuestionCommand;
import com.trendizm.backend.item.application.dto.ItemCommentsResponse;
import com.trendizm.backend.item.application.dto.command.ItemQuestionQuery;
import com.trendizm.backend.item.application.dto.ItemRecommendationsResponse;
import com.trendizm.backend.item.application.dto.ItemQuestionSummaryResponse;
import com.trendizm.backend.item.application.dto.ItemsUnlockedMeResponse;
import com.trendizm.backend.item.application.dto.command.UpdateItemCommentCommand;
import java.util.List;
import java.util.Optional;

/**
 * 트렌드 아이템 유스케이스 (in 포트). 질문 글·댓글·댓글 공감·추천 아이템을 다룬다.
 * 관리자가 숨긴 질문 글(HIDDEN)은 일반 조회와 쓰기에서 없는 글로 취급한다(ITEM_QUESTION_NOT_FOUND).
 * viewerId는 보는 사람의 회원 id이고, 로그인하지 않았으면 null이다.
 */
public interface ItemService {

    /**
     * 공개 질문 글 목록. sort는 최신순·오래된 순·추천 아이템 많은 순·좋아요 순이다.
     * 질문마다 "추천해요" 많은 추천 아이템 최대 5개를 잠긴 미리보기로 함께 담는다
     */
    PageResponse<ItemsResponse> getQuestions(ItemQuestionQuery query);

    /**
     * 질문 글 상세. 조회수를 1 올린다. 로그인한 회원은 글마다 24시간에 한 번만 센다(ItemViewStore).
     * 로그인하지 않았으면 볼 때마다 센다
     */
    ItemResponse getQuestion(Long questionId, Long viewerId);

    /**
     * ids 중 공개 질문 글만 목록 한 줄과 같은 모양으로, ids 순서대로 준다. 없거나 숨긴 글은 빠진다.
     * 다른 도메인이 글 id만 갖고 있을 때 쓴다(저장한 콘텐츠 목록, 저장할 때 공개 글인지 확인). 조회수는 올리지 않는다.
     * 댓글 수는 viewerId가 볼 수 있는 댓글만 센다(null이면 비로그인처럼 추천 아이템 댓글을 세지 않는다)
     */
    List<ItemQuestionSummaryResponse> getPublicQuestions(List<Long> questionIds, Long viewerId);

    /** 이전/다음 글 (공개 글 기준). 글이 없거나 숨겨졌으면 ITEM_QUESTION_NOT_FOUND */
    ItemAdjacentResponse getAdjacentQuestions(Long questionId);

    ItemsResponse.Create createQuestion(CreateItemQuestionCommand command);

    /**
     * 관리자 숨김·숨김 해제. 관리자 API(admin 패키지)에서 호출한다. 숨기면 그 글의 처리 대기 신고를 닫는다.
     * 숨긴 글도 찾으며, 없으면 ITEM_QUESTION_NOT_FOUND.
     * 글을 잠그고 판단하며, 이번 호출로 공개 → 숨김이 됐으면 작성자 id를 돌려준다(관리자 조치 알림용). 그 밖에는 비어 있다
     */
    Optional<Long> changeQuestionVisibility(Long questionId, boolean visible);

    /**
     * 추천 아이템 관리자 숨김·숨김 해제. 숨기면 목록·미리보기·추천 수에서 빠지고, 등록자와 이미 열람한 회원에게도 보이지 않으며,
     * 열람·추천해요·신고는 ITEM_RECOMMENDATION_NOT_FOUND가 된다. 열람 기록과 포인트는 그대로 둔다(되돌려 주지 않는다).
     * 숨길 때는 그 아이템의 처리 대기 신고를 닫는다. 숨긴 아이템과 숨긴 질문 글의 아이템도 찾으며, 없으면 ITEM_RECOMMENDATION_NOT_FOUND.
     * 아이템을 잠그고 판단하며, 이번 호출로 공개 → 숨김이 됐으면 등록자 id를 돌려준다(관리자 조치 알림용). 그 밖에는 비어 있다
     */
    Optional<Long> changeRecommendationVisibility(Long recommendationId, boolean visible);

    /**
     * 회원이 등록한 추천 아이템에 복사해 둔 연령대·성별을 비운다(숨긴 아이템 포함). 탈퇴 30일 뒤 익명화할 때 member가 사용자화 정보를
     * 지우므로, 복사한 값도 남기지 않는다(MemberAnonymizedEvent)
     */
    void clearRecommenderProfile(Long userId);

    /** 댓글 목록 (최신순). 댓글마다 대댓글을 오래된 순으로 함께 담는다. page·size는 댓글(대댓글 제외) 기준 */
    default PageResponse<ItemCommentsResponse> getComments(Long questionId, Long viewerId, int page, int size) {
        return getComments(questionId, viewerId, ItemCommentSort.LATEST, page, size);
    }

    /** 댓글 목록. sort는 최신순 또는 공감 많은 순이고, 대댓글은 정렬과 상관없이 오래된 순이다 */
    PageResponse<ItemCommentsResponse> getComments(Long questionId, Long viewerId, ItemCommentSort sort,
                                                   int page, int size);

    /**
     * 댓글을 단다. 대댓글은 같은 글의 댓글에만 달 수 있다(대댓글에 답글 불가). 아니면 ITEM_INVALID_PARENT_COMMENT.
     * itemId가 있으면 그 추천 아이템 댓글이다. 이 글의 공개 아이템이 아니거나 숨긴 아이템이면 ITEM_RECOMMENDATION_NOT_FOUND,
     * 열람하지도 등록하지도 않았으면 ITEM_COMMENT_ITEM_LOCKED. 대댓글의 아이템은 요청과 상관없이 부모 댓글을 따른다.
     */
    ItemCommentsResponse createComment(CreateItemCommentCommand command);

    /**
     * 내 댓글 수정(내용만). 없거나 삭제됐거나 숨긴 질문 글의 댓글이면 ITEM_COMMENT_NOT_FOUND,
     * 다른 사람의 댓글이면 ITEM_COMMENT_FORBIDDEN
     */
    ItemsCommentResponse updateComment(UpdateItemCommentCommand command);

    /**
     * 내 댓글 삭제(논리 삭제). 공감도 함께 지운다. 대댓글이 남아 있으면 목록에 "삭제된 댓글"로 흔적만 남는다.
     * 실패 조건은 updateComment와 같다
     */
    void deleteComment(Long commentId, Long userId);

    /**
     * 질문 글에 "좋아요". 이미 눌렀으면 아무것도 하지 않는다.
     * 없거나 숨긴 글이면 ITEM_QUESTION_NOT_FOUND, 내 글이면 ITEM_QUESTION_LIKE_OWN_QUESTION
     */
    void likeQuestion(Long questionId, Long userId);

    /** "좋아요" 취소. 누르지 않았으면 아무것도 하지 않는다 */
    void unlikeQuestion(Long questionId, Long userId);

    /**
     * 질문자가 해결됐다고 표시한다(solved = true) 또는 푼다(false). 이미 그 상태면 그대로 둔다.
     * 없거나 숨긴 글이면 ITEM_QUESTION_NOT_FOUND, 질문자가 아니면 ITEM_SOLVE_FORBIDDEN
     */
    void changeSolved(Long questionId, Long userId, boolean solved);

    /**
     * 질문 글·댓글·추천 아이템의 작성자를 차단한다(트렌드 아이템 안에서만). 이미 차단했으면 그대로 둔다.
     * 없는 대상이면 각 대상의 NOT_FOUND, 내 글이면 ITEM_BLOCK_SELF
     */
    void blockQuestionAuthor(Long questionId, Long userId);

    void blockCommentAuthor(Long commentId, Long userId);

    void blockRecommendationAuthor(Long recommendationId, Long userId);

    /** 내 차단 목록(최근 것부터) */
    List<ItemsBlocksResponse> getBlocks(Long userId);

    /** 내 차단 하나를 푼다. 없거나 남의 차단이면 ITEM_BLOCK_NOT_FOUND */
    void unblock(Long blockId, Long userId);

    /** 회원이 한 차단을 모두 지운다. 탈퇴 익명화 때 부른다 */
    void clearBlocks(Long userId);

    /** 이미 공감했으면 아무것도 하지 않는다 */
    void likeComment(Long commentId, Long userId);

    /** 공감하지 않았으면 아무것도 하지 않는다 */
    void unlikeComment(Long commentId, Long userId);

    /**
     * 추천 아이템 목록 ("추천해요" 많은 순, 같으면 먼저 등록한 순).
     * 보는 사람이 등록했거나 열람한 아이템은 열린 상태, 나머지는 잠긴 상태다
     */
    List<ItemRecommendationsResponse> getRecommendations(Long questionId, Long viewerId);

    /**
     * 내가 연 추천 아이템(마이페이지 열어본 아이템). 최근에 연 것부터.
     * 아이템이나 질문 글이 숨겨졌으면 available = false로 남기고 내용은 주지 않는다
     */
    PageResponse<ItemsUnlockedMeResponse> getMyUnlocks(Long userId, int page, int size);

    /** 추천 아이템 등록. 해당 없음을 다른 광고 표시와 함께 고르면 ITEM_AD_DISCLOSURE_CONFLICT */
    ItemRecommendationsResponse createRecommendation(CreateItemCommand command);

    /**
     * 추천 아이템 잠금 해제. 열람자에게서 열람 가격(100P)을 차감하고 등록자에게 같은 금액을 적립한 뒤, 열린 아이템을 돌려준다.
     * 이미 열람했거나 내가 등록한 아이템이면 포인트를 쓰지 않고 열린 아이템을 돌려준다.
     * 없거나 숨긴 질문 글의 아이템이면 ITEM_RECOMMENDATION_NOT_FOUND, 포인트가 부족하면 포인트 도메인의 INSUFFICIENT_POINT_BALANCE
     */
    ItemsRecommendationUnlockResponse unlockRecommendation(Long recommendationId, Long userId);

    /**
     * 추천 아이템에 "추천해요"를 누른다. 이미 눌렀으면 아무것도 하지 않는다.
     * 없거나 숨긴 질문 글의 아이템이면 ITEM_RECOMMENDATION_NOT_FOUND, 내가 등록한 아이템이면 ITEM_LIKE_OWN_ITEM,
     * 잠금 해제하지 않은 아이템이면 ITEM_LIKE_NOT_UNLOCKED
     */
    void likeRecommendation(Long recommendationId, Long userId);

    /** "추천해요" 취소. 누르지 않았으면 아무것도 하지 않는다 */
    void unlikeRecommendation(Long recommendationId, Long userId);

    /** 회원이 쓴 아이템 댓글 수(대댓글 포함, 삭제한 댓글 제외). 마이페이지 활동 요약(사용자 화면용, 관리자 활동 수와 따로 둔다) */
    long countComments(Long userId);
}
