package com.trendizm.backend.item.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.item.application.dto.ItemAccuseTargetResponse;
import com.trendizm.backend.item.application.dto.ItemActivityCountsResponse;
import com.trendizm.backend.item.application.dto.ItemMemberActivityResponse;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Map;

/**
 * 관리자의 트렌드 아이템 처리와 신고 대상 조회. 관리자 API(admin 패키지)가 부른다.
 * 처리하면 그 대상의 처리 대기 신고를 닫는다(AccuseService.closeOpenAccuses). 질문 글·추천 아이템 숨김은
 * ItemService.changeQuestionVisibility·changeRecommendationVisibility
 */
public interface ItemModerationService {

    /** 관리자 신고 목록에 붙일 질문 글 정보. 없는 id는 빠진다. 숨긴 글도 준다 */
    List<ItemAccuseTargetResponse> getQuestionTargets(Collection<Long> questionIds);

    /** 관리자 신고 목록에 붙일 추천 아이템 정보(속한 질문 글 포함). 없는 id는 빠진다. 숨긴 아이템도 준다 */
    List<ItemAccuseTargetResponse> getRecommendationTargets(Collection<Long> itemIds);

    /** 관리자 신고 목록에 붙일 댓글·대댓글 정보(속한 질문 글 포함). 없는 id는 빠진다. 삭제된 댓글도 준다 */
    List<ItemAccuseTargetResponse> getCommentTargets(Collection<Long> commentIds);

    /**
     * 댓글·대댓글을 지운다. 행은 남기고 공감을 정리한 뒤 삭제 표시만 한다(화면에는 "삭제된 댓글").
     * 숨긴 질문 글의 댓글도 지울 수 있다. 그 댓글의 대기 신고를 닫는다.
     * 작성자가 이미 지운 댓글이면 남은 대기 신고만 닫는다. 없는 댓글이거나, 이미 지웠고 대기 신고도 없으면 ITEM_COMMENT_NOT_FOUND.
     * 댓글을 잠근 뒤 판단하며, 이번 호출로 지웠으면 작성자 id를 돌려준다(관리자 조치 알림용). 이미 지운 댓글이면 비어 있다
     */
    Optional<Long> deleteComment(Long commentId);

    /**
     * 추천 아이템을 운영자 확인 광고로 표시하거나(marked = true) 표시를 푼다(false). 추천한 사람이 고른 광고 표시는 그대로 둔다.
     * 표시할 때는 그 아이템의 대기 신고를 닫는다. 없는 아이템이면 ITEM_RECOMMENDATION_NOT_FOUND
     */
    void changeAdminAd(Long itemId, boolean marked);

    /** 회원별 활동 수(관리자 회원 관리). 받은 회원 id는 활동이 없어도 모두 결과에 있다 */
    Map<Long, ItemActivityCountsResponse> getActivityCounts(Collection<Long> memberIds);

    /** 회원이 쓴 질문 글. 최근 순(작성 시각, 같으면 id 내림차순). 숨긴 글도 넣는다 */
    PageResponse<ItemMemberActivityResponse> getMemberQuestions(Long memberId, int page, int size);

    /**
     * 회원이 등록한 추천 아이템. 최근 순(작성 시각, 같으면 id 내림차순). 숨긴 아이템도 넣는다.
     * 질문 제목은 그 페이지를 한 번에 읽는다
     */
    PageResponse<ItemMemberActivityResponse> getMemberRecommendations(Long memberId, int page, int size);

    /**
     * 회원이 쓴 아이템 댓글·대댓글. 최근 순(작성 시각, 같으면 id 내림차순). 지운 댓글은 뺀다.
     * 질문 제목은 그 페이지를 한 번에 읽는다
     */
    PageResponse<ItemMemberActivityResponse> getMemberComments(Long memberId, int page, int size);
}
