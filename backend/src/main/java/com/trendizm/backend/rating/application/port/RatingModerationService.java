package com.trendizm.backend.rating.application.port;

import com.trendizm.backend.rating.application.dto.RatingAccuseTarget;
import java.util.Collection;
import java.util.List;

/** 관리자의 호불호 평점 처리와 신고 대상 조회. 관리자 API(admin 패키지)가 부른다 */
public interface RatingModerationService {

    /** 관리자 신고 목록에 붙일 후기 정보(속한 콘텐츠 포함). 없는 id는 빠진다. 숨긴 콘텐츠의 후기도 준다 */
    List<RatingAccuseTarget> getReviewTargets(Collection<Long> reviewIds);
}
