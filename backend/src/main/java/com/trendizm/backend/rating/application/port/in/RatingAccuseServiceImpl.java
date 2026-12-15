package com.trendizm.backend.rating.application.port.in;

import com.trendizm.backend.accuse.application.dto.RatingsReviewAccusesResponse;
import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.rating.application.dto.command.CreateRatingAccuseCommand;
import com.trendizm.backend.rating.application.exception.RatingErrorCode;
import com.trendizm.backend.rating.application.port.RatingAccuseService;
import com.trendizm.backend.rating.application.port.out.RatingContentRepository;
import com.trendizm.backend.rating.application.port.out.RatingRepository;
import com.trendizm.backend.rating.domain.entity.Rating;
import com.trendizm.backend.rating.domain.entity.RatingContent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RatingAccuseServiceImpl implements RatingAccuseService {

    private final RatingRepository ratingRepository;
    private final RatingContentRepository contentRepository;
    /** 호출 방향은 rating → accuse만이다. accuse는 rating을 부르지 않는다 */
    private final AccuseService accuseService;

    /**
     * 작성자가 가린 후기(warning)도 내용을 펼쳐 볼 수 있으니 그대로 신고할 수 있다. 신고받은 회원은 후기 작성자다.
     * 후기는 다시 저장하면 수정되므로 신고 당시의 본문을 함께 남긴다. 관리자 신고 카드의 "지금 글"이 본문이라 같은 기준으로 비교한다
     * (제목·별점만 바꾼 것은 남지 않는다)
     */
    @Override
    @Transactional
    public RatingsReviewAccusesResponse accuseReview(CreateRatingAccuseCommand command) {
        Rating review = ratingRepository.findById(command.reviewId())
                .filter(Rating::isPublic)
                .filter(found -> contentRepository.findById(found.getContentId())
                        .filter(RatingContent::isPublic)
                        .isPresent())
                .orElseThrow(() -> new BusinessException(RatingErrorCode.RATING_REVIEW_NOT_FOUND));
        return accuseService.accuseRatingsReview(new CreateAccuseCommand(Rating.TABLE_NAME, review.getId(),
                review.getUserId(), command.userId(), command.reason(), command.description(), review.getBody()));
    }
}
