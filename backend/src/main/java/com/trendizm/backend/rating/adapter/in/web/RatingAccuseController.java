package com.trendizm.backend.rating.adapter.in.web;

import com.trendizm.backend.accuse.application.dto.RatingsReviewAccusesResponse;
import com.trendizm.backend.rating.adapter.in.web.dto.CreateRatingAccuseRequest;
import com.trendizm.backend.rating.application.port.RatingAccuseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 호불호 평점 후기 신고 API. 쓰기 요청이라 로그인이 필요하다 (auth/adapter/out/security/SecurityConfig).
 * 한 사람은 같은 후기를 한 번만 신고할 수 있고, 자기가 쓴 후기는 신고할 수 없다.
 */
@RestController
@RequestMapping("/api/ratings")
@RequiredArgsConstructor
public class RatingAccuseController {

    private final RatingAccuseService ratingAccuseService;

    @PostMapping("/reviews/{reviewId}/accuses")
    @ResponseStatus(HttpStatus.CREATED)
    public RatingsReviewAccusesResponse accuseReview(
            @PathVariable Long reviewId,
            @AuthenticationPrincipal(expression = "id") Long userId,
            @Valid @RequestBody CreateRatingAccuseRequest request) {
        return ratingAccuseService.accuseReview(request.toCommand(reviewId, userId));
    }
}
