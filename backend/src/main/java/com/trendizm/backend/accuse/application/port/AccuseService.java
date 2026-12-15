package com.trendizm.backend.accuse.application.port;

import com.trendizm.backend.accuse.application.dto.AccuseDetailResponse;
import com.trendizm.backend.accuse.application.dto.AccuseTargetSummaryResponse;
import com.trendizm.backend.accuse.application.dto.AdminAccusesAutoHideResponse;
import com.trendizm.backend.accuse.application.dto.ClosedAccuseSummaryResponse;
import com.trendizm.backend.accuse.application.dto.ItemAccusesResponse;
import com.trendizm.backend.accuse.application.dto.ItemsCommentAccusesResponse;
import com.trendizm.backend.accuse.application.dto.ItemsRecommendationAccusesResponse;
import com.trendizm.backend.accuse.application.dto.LookupCommentAccusesResponse;
import com.trendizm.backend.accuse.application.dto.LookupInterpretationAccusesResponse;
import com.trendizm.backend.accuse.application.dto.LookupMemeAccusesResponse;
import com.trendizm.backend.accuse.application.dto.RatingsReviewAccusesResponse;
import com.trendizm.backend.accuse.application.dto.ReceivedAccuseResponse;
import com.trendizm.backend.accuse.application.dto.ReceivedAccuseStatsResponse;
import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.global.response.PageResponse;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 신고. 다른 도메인이 자기 대상(밈 문서 등)이 있는지 확인한 뒤 호출한다. accuse는 다른 도메인을 부르지 않는다.
 */
public interface AccuseService {

    /**
     * 신고를 저장한다. 신고한 회원이 대상의 작성자면 ACCUSE_OWN_TARGET, 사유가 없는 값이면 ACCUSE_INVALID_REASON,
     * 내용에 제어 문자(NULL 문자 등, 줄바꿈·탭 제외)가 있으면 ACCUSE_DESCRIPTION_INVALID,
     * 기타인데 내용이 비었으면(보이는 글자가 없는 경우 포함) ACCUSE_DESCRIPTION_REQUIRED,
     * 내용이 500자를 넘으면 ACCUSE_DESCRIPTION_TOO_LONG, 같은 사람이 같은 대상을 이미 신고했으면(처리된 신고 포함)
     * ACCUSE_ALREADY_EXISTS. target이 비었거나 30자를 넘으면 호출한 쪽의 잘못이라 IllegalArgumentException.
     * 저장한 뒤 그 대상의 처리 대기 신고 수가 기준 수(trendizm.accuse.threshold, 기본 3)와 같아지면
     * AccuseThresholdReachedEvent를 발행한다. 신고 누적 자동 숨김이 켜져 있고 자동 숨김 기준 수 이상이면
     * AccuseAutoHideReachedEvent도 발행한다(#210).
     * 응답은 밈 신고(/api/lookup/memes/{memeId}/accuses) 응답이다. 다른 URL은 아래 URL별 메서드를 쓴다
     */
    LookupMemeAccusesResponse accuseLookupMeme(CreateAccuseCommand command);

    /** accuseLookupMeme과 같다. 해석 신고(/api/lookup/interpretations/{interpretationId}/accuses) 응답으로 준다 */
    LookupInterpretationAccusesResponse accuseLookupInterpretation(CreateAccuseCommand command);

    /** accuseLookupMeme과 같다. 밈 댓글 신고(/api/lookup/comments/{commentId}/accuses) 응답으로 준다 */
    LookupCommentAccusesResponse accuseLookupComment(CreateAccuseCommand command);

    /** accuseLookupMeme과 같다. 평가 리뷰 신고(/api/ratings/reviews/{reviewId}/accuses) 응답으로 준다 */
    RatingsReviewAccusesResponse accuseRatingsReview(CreateAccuseCommand command);

    /** accuseLookupMeme과 같다. 질문 신고(/api/items/{itemId}/accuses) 응답으로 준다 */
    ItemAccusesResponse accuseItem(CreateAccuseCommand command);

    /** accuseLookupMeme과 같다. 추천 신고(/api/items/recommendations/{recommendationId}/accuses) 응답으로 준다 */
    ItemsRecommendationAccusesResponse accuseItemsRecommendation(CreateAccuseCommand command);

    /** accuseLookupMeme과 같다. 질문 댓글 신고(/api/items/comments/{commentId}/accuses) 응답으로 준다 */
    ItemsCommentAccusesResponse accuseItemsComment(CreateAccuseCommand command);

    /**
     * 대상의 처리 대기 중인 신고를 모두 닫는다(closed_at과 close_action을 채운다. 행은 지우지 않는다).
     * 관리자가 대상을 처리(숨김·삭제·기각 등)할 때 부른다. action은 처리 slug다:
     * dismissed(기각), hidden(숨김), warned(경고), deleted(삭제), ad_marked(광고 표시).
     * 닫은 신고 수를 돌려주고, 대기 중인 신고가 없으면 0. 이미 닫힌 신고는 처음 처리한 시각과 처리를 그대로 둔다.
     * 대기 신고를 잠가서 닫으므로, 다른 처리가 거의 동시에 먼저 닫은 신고는 건드리지 않고 세지 않는다(#218).
     * action이 그 밖의 값이면 부른 쪽의 잘못이라 IllegalArgumentException
     */
    int closeOpenAccuses(String target, Long targetId, String action);

    /**
     * 대상들(target의 targetIds) 중 회원이 이미 신고한 대상 id. 처리된 신고도 포함한다(다시 신고할 수 없으므로).
     * 다른 도메인이 목록·상세 응답에 "내가 신고했는지"를 채울 때 쓴다. userId가 null이거나 targetIds가 비었으면 빈 집합
     */
    Set<Long> getAccusedTargetIds(String target, Collection<Long> targetIds, Long userId);

    /**
     * 관리자 신고 목록(처리 대기). targets(대상 테이블 이름 상수들)의 처리 대기 신고가 있는 대상을 한 목록으로,
     * 신고 수가 많은 순으로 준다. 같으면 마지막 신고가 최근인 순이다. 처리된 신고는 세지 않는다. targets가 비었으면 빈 목록
     */
    PageResponse<AccuseTargetSummaryResponse> getOpenAccuseSummaries(Collection<String> targets, int page, int size);

    /**
     * 관리자 신고 목록(처리됨). targets 중 since 이후에 처리된 신고가 있는 대상을 최근 처리 순으로 준다.
     * since는 어느 대상을 보일지만 정하고, 신고 수·사유별 건수는 그 대상의 처리된 신고를 모두 센다(getClosedAccuses와 수가 같다).
     * 처리 뒤 다시 들어온 대기 신고는 세지 않는다(그 대상은 처리 대기 목록에도 나온다). targets가 비었으면 빈 목록
     */
    PageResponse<ClosedAccuseSummaryResponse> getClosedAccuseSummaries(Collection<String> targets, LocalDateTime since,
                                                                       int page, int size);

    /** 관리자용. 대상의 처리 대기 신고를 오래된 순으로. 없으면 빈 목록 */
    List<AccuseDetailResponse> getOpenAccuses(String target, Long targetId);

    /** 관리자용. 대상의 처리된 신고를 오래된 순으로. 없으면 빈 목록 */
    List<AccuseDetailResponse> getClosedAccuses(String target, Long targetId);

    /**
     * 관리자용. 대상들(target의 targetIds)별 처리 대기 신고 수. 대기 신고가 없는 대상은 결과에 없다(0으로 본다).
     * targetIds가 비었으면 빈 Map
     */
    Map<Long, Long> countOpenAccuses(String target, Collection<Long> targetIds);

    /**
     * 관리자용. target에서 처리 대기 신고가 있는 대상 전부의 대상별 신고 수. 대상 id를 미리 모를 때 쓴다
     * (예: 신고 접수된 글만 보기, 평점 콘텐츠별 신고 수를 그 콘텐츠의 후기 신고로 셀 때). 대기 신고가 없으면 빈 Map
     */
    Map<Long, Long> countAllOpenAccuses(String target);

    /** 관리자용. 회원이 받은 신고(그 회원의 글이 신고된 것). 최신순이고 처리된 신고도 준다 */
    PageResponse<ReceivedAccuseResponse> getReceivedAccuses(Long memberId, int page, int size);

    /** 관리자용. 회원이 받은 신고 중 처리 대기 신고 건수와 조치된·광고 표시된 글 수. 전체 수는 getReceivedAccuses의 totalElements를 쓴다 */
    ReceivedAccuseStatsResponse getReceivedAccuseStats(Long memberId);

    /** 관리자용. target에서 처리 대기 신고가 하나라도 있는 대상 수 */
    long countOpenTargets(String target);

    /** 신고 누적 자동 숨김 설정(#210). 저장된 적이 없으면 기본값(꺼짐, 기준 10) */
    AdminAccusesAutoHideResponse getAutoHideSetting();

    /** 자동 숨김을 켜고 끄고 기준 수를 바꾼다. 기준 수가 3~100 밖이면 ACCUSE_INVALID_AUTO_HIDE_THRESHOLD */
    AdminAccusesAutoHideResponse changeAutoHideSetting(boolean enabled, int threshold);

    /**
     * 대상의 자동 숨김(AUTO_HIDDEN) 신고를 위반 확정(HIDDEN)으로 바꾼다. 처리 시각은 그대로 두고, 글을 다시 숨기거나
     * 알림을 내지 않는다. 가장 최근에 닫힌 묶음(처리 시각이 가장 늦은 신고들)이 자동 숨김일 때만 그 묶음을 바꾸고, 앞선 자동 숨김은 그대로 둔다.
     * 바꾼 신고 수를 돌려주고, 자동 숨김 신고가 없으면 0. 다른 처리(기각·숨김 등)는 그대로 둔다
     */
    int confirmAutoHide(String target, Long targetId);

    /** 대상들(target의 targetIds) 중 신고된 적이 있는 것이 하나라도 있는지(처리된 신고 포함). 다른 도메인이 글을 지워도 되는지 볼 때 쓴다 */
    boolean hasAccuses(String target, Collection<Long> targetIds);
}
