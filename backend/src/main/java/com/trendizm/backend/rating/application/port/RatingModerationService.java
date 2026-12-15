package com.trendizm.backend.rating.application.port;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.rating.application.dto.RatingAccuseTargetResponse;
import com.trendizm.backend.rating.application.dto.RatingMemberActivityResponse;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** 관리자용 호불호 평점 신고 대상 조회. 관리자 API(admin 패키지)가 부른다. 후기 숨김은 RatingService.changeReviewVisibility */
public interface RatingModerationService {

    /** 관리자 신고 목록에 붙일 후기 정보(속한 콘텐츠 포함). 없는 id는 빠진다. 숨긴 후기와 숨긴 콘텐츠의 후기도 준다 */
    List<RatingAccuseTargetResponse> getReviewTargets(Collection<Long> reviewIds);

    /** 회원별로 쓴 후기 수(관리자 회원 관리, 숨긴 후기 포함). 후기가 없는 회원은 결과에 없다 */
    Map<Long, Long> getReviewCounts(Collection<Long> memberIds);

    /**
     * 회원이 쓴 후기. 최근 순(작성 시각, 같으면 id 내림차순). 숨긴 후기도 넣는다.
     * 콘텐츠 제목은 그 페이지를 한 번에 읽는다
     */
    PageResponse<RatingMemberActivityResponse> getMemberReviews(Long memberId, int page, int size);
}
