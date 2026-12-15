package com.trendizm.backend.rating.application.port;

import com.trendizm.backend.accuse.application.dto.RatingsReviewAccusesResponse;
import com.trendizm.backend.rating.application.dto.command.CreateRatingAccuseCommand;

/**
 * 호불호 평점 후기 신고. 후기를 확인한 뒤 신고 저장은 accuse 도메인(AccuseService)에 맡긴다.
 * 자기 글·사유·내용 검사와 중복 신고(ACCUSE_OWN_TARGET, ACCUSE_ALREADY_EXISTS 등)는 AccuseService의 규칙을 따른다.
 * 평점 콘텐츠 자체는 관리자가 등록하므로 신고 대상이 아니다
 */
public interface RatingAccuseService {

    /** 후기를 신고한다. 없거나 관리자가 숨긴 후기, 숨긴 콘텐츠의 후기면 RATING_REVIEW_NOT_FOUND. 후기 작성자는 신고할 수 없다 */
    RatingsReviewAccusesResponse accuseReview(CreateRatingAccuseCommand command);
}
