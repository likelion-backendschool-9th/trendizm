package com.trendizm.backend.rating.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.rating.application.dto.RatingAudienceResponse;
import com.trendizm.backend.rating.application.dto.RatingContentSummaryResponse;
import com.trendizm.backend.rating.application.dto.RatingResponse;
import com.trendizm.backend.rating.application.dto.RatingReviewsMeResponse;
import com.trendizm.backend.rating.application.dto.RatingReviewsResponse;
import com.trendizm.backend.rating.application.dto.RatingsResponse;
import com.trendizm.backend.rating.application.dto.command.RatingAudienceQuery;
import com.trendizm.backend.rating.application.dto.command.RatingContentQuery;
import com.trendizm.backend.rating.application.dto.command.RatingReviewQuery;
import com.trendizm.backend.rating.application.dto.command.RegisterRatingContentCommand;
import com.trendizm.backend.rating.application.dto.command.SaveRatingReviewCommand;
import java.util.List;
import java.util.Optional;

/**
 * 호불호 평점 유스케이스 (in 포트). 콘텐츠 등록·숨김·조회, 후기 작성·조회, 후기 공감을 다룬다.
 * 관리자가 숨긴 콘텐츠(HIDDEN)는 일반 조회에서 없는 콘텐츠로 취급한다(RATING_CONTENT_NOT_FOUND).
 */
public interface RatingService {

    /** 공개 콘텐츠 목록 (최신 등록순). 콘텐츠마다 호/불호 집계를 담는다 */
    PageResponse<RatingsResponse> getContents(RatingContentQuery query);

    /** 공개 콘텐츠 상세. 호/불호 수·비율과 각각의 평균 별점을 담는다 */
    RatingResponse getContent(Long contentId);

    /**
     * ids 중 공개 콘텐츠만 목록 한 줄과 같은 모양으로, ids 순서대로 준다. 없거나 숨긴 콘텐츠는 빠진다.
     * 호/불호 집계는 담고 미리보기 후기는 비워 둔다. 다른 도메인이 콘텐츠 id만 갖고 있을 때 쓴다
     * (저장한 콘텐츠 목록, 저장할 때 공개 콘텐츠인지 확인)
     */
    List<RatingContentSummaryResponse> getPublicContents(List<Long> contentIds);

    /**
     * 관리자 콘텐츠 등록. 관리자 API(POST /api/admin/ratings)에서 호출한다.
     * 없는 소분류 slug면 RATING_INVALID_CATEGORY, 없는 진행 상태 slug면 RATING_INVALID_STATUS,
     * 추가 정보에 그 소분류에서 쓸 수 없는 키가 있으면 RATING_INVALID_EXTRA_KEY (RatingContentExtraKey 참고)
     */
    RatingResponse registerContent(RegisterRatingContentCommand command);

    /**
     * 관리자 숨김·숨김 해제. 관리자 API에서 호출한다. 진행 상태(status)와는 별개다.
     * 숨긴 콘텐츠도 찾으며, 없으면 RATING_CONTENT_NOT_FOUND
     */
    void changeContentVisibility(Long contentId, boolean visible);

    /**
     * 후기 관리자 숨김·숨김 해제. 작성자가 경고문으로 가리는 것(warning)과는 별개다.
     * 숨기면 목록·미리보기·호/불호 집계·평균 별점·콘텐츠 정렬에서 빠지고, 공감·신고는 RATING_REVIEW_NOT_FOUND가 된다.
     * 숨길 때는 그 후기의 처리 대기 신고를 닫는다. 후기 수정 시각(updatedAt)과 작성 보상 포인트는 바꾸지 않는다.
     * 숨긴 후기와 숨긴 콘텐츠의 후기도 찾으며, 없으면 RATING_REVIEW_NOT_FOUND.
     * 이번 호출로 공개 → 숨김이 됐으면 작성자 id를 돌려준다(관리자 조치 알림용). 이미 그 상태였거나 숨김 해제면 비어 있다
     */
    Optional<Long> changeReviewVisibility(Long reviewId, boolean visible);

    /**
     * 공개 콘텐츠를 좋아한(싫어한) 사람들의 공통 특성 TOP5. 공개 후기를 남긴 회원(탈퇴 회원 제외)의 현재 사용자화 정보로 센다.
     * 회원이 적으면 값을 숨긴다(RatingAudienceResponse 참고). 없거나 숨긴 콘텐츠면 RATING_CONTENT_NOT_FOUND
     */
    RatingAudienceResponse getAudience(RatingAudienceQuery query);

    /** 공개 콘텐츠의 공개 후기 목록. 호/불호로 거르고 정렬한다. 후기마다 공감 수와 보는 사람이 공감했는지를 담는다 */
    PageResponse<RatingReviewsResponse> getReviews(RatingReviewQuery query);

    /**
     * 이 회원이 이 콘텐츠에 쓴 후기(호/불호와 상관없이 하나). 후기 목록의 정렬·페이지에 없어도 "내 후기 수정" 폼을 채우는 데 쓴다.
     * 관리자가 숨긴 후기도 작성자 본인에게는 돌려준다(hiddenByAdmin = true, 수정은 할 수 없다). 쓴 후기가 없으면 빈 값, 숨겼거나 없는 콘텐츠면 RATING_CONTENT_NOT_FOUND
     */
    Optional<RatingReviewsMeResponse> getMyReview(Long contentId, Long userId);

    /**
     * 후기 작성·수정. 콘텐츠당 한 회원의 후기는 하나라서, 이미 있으면 수정한다.
     * 처음 작성할 때만 후기 보상 포인트를 준다. 숨겼거나 없는 콘텐츠면 RATING_CONTENT_NOT_FOUND,
     * 관리자가 숨긴 후기를 수정하면 RATING_REVIEW_HIDDEN
     */
    RatingReviewsResponse.Save saveReview(SaveRatingReviewCommand command);

    /** 후기 공감. 이미 공감했으면 아무것도 하지 않는다. 없거나 숨긴 후기, 숨긴 콘텐츠의 후기면 RATING_REVIEW_NOT_FOUND */
    void likeReview(Long reviewId, Long userId);

    /** 후기 공감 취소. 공감하지 않았으면 아무것도 하지 않는다 */
    void unlikeReview(Long reviewId, Long userId);
}
