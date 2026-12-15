package com.trendizm.backend.rating.application.port.in;

import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.rating.application.dto.RatingAccuseTargetResponse;
import com.trendizm.backend.rating.application.dto.RatingMemberActivityResponse;
import com.trendizm.backend.rating.application.port.RatingModerationService;
import com.trendizm.backend.rating.application.port.out.RatingContentRepository;
import com.trendizm.backend.rating.application.port.out.RatingRepository;
import com.trendizm.backend.rating.application.port.out.external.ReviewCount;
import com.trendizm.backend.rating.domain.entity.Rating;
import com.trendizm.backend.rating.domain.entity.RatingContent;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RatingModerationServiceImpl implements RatingModerationService {

    private static final Sort LATEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final RatingRepository ratingRepository;
    private final RatingContentRepository contentRepository;

    /** 후기 → 콘텐츠 순으로 묶음 조회한다(쿼리 2번) */
    @Override
    public List<RatingAccuseTargetResponse> getReviewTargets(Collection<Long> reviewIds) {
        if (reviewIds.isEmpty()) {
            return List.of();
        }
        List<Rating> reviews = ratingRepository.findByIdIn(reviewIds);
        List<Long> contentIds = reviews.stream().map(Rating::getContentId).distinct().toList();
        Map<Long, RatingContent> contents = contentIds.isEmpty() ? Map.of() : contentRepository.findByIdIn(contentIds)
                .stream().collect(Collectors.toMap(RatingContent::getId, Function.identity()));
        return reviews.stream()
                .map(review -> {
                    RatingContent content = contents.get(review.getContentId());
                    return new RatingAccuseTargetResponse(review.getId(), review.getUserId(), review.getTitle(),
                            review.getBody(), review.getWarning(), status(review, content),
                            review.getContentId(), content == null ? null : content.getTitle(),
                            review.getSentiment().getSlug(), review.getUpdatedAt());
                })
                .toList();
    }

    @Override
    public Map<Long, Long> getReviewCounts(Collection<Long> memberIds) {
        return memberIds.isEmpty() ? Map.of() : ratingRepository.countGroupByUserId(memberIds).stream()
                .collect(Collectors.toMap(ReviewCount::userId, ReviewCount::count));
    }

    /** 후기 목록과 그 페이지의 콘텐츠를 한 번에 읽는다 */
    @Override
    public PageResponse<RatingMemberActivityResponse> getMemberReviews(Long memberId, int page, int size) {
        Page<Rating> reviews = ratingRepository.findByUserId(memberId, PageRequest.of(page, size, LATEST_FIRST));
        List<Long> contentIds = reviews.getContent().stream().map(Rating::getContentId).distinct().toList();
        Map<Long, RatingContent> contents = contentIds.isEmpty() ? Map.of() : contentRepository.findByIdIn(contentIds)
                .stream().collect(Collectors.toMap(RatingContent::getId, Function.identity()));
        return PageResponse.from(reviews, review -> {
            RatingContent content = contents.get(review.getContentId());
            boolean hidden = !review.isPublic();
            return new RatingMemberActivityResponse(review.getId(), review.getCreatedAt(), review.getTitle(), review.getBody(),
                    hidden, review.getContentId(), content == null ? "" : content.getTitle(),
                    !hidden && content != null && content.isPublic(),
                    review.getSentiment().name().toLowerCase(Locale.ROOT));
        });
    }

    /** 후기 자신의 숨김을 먼저 본다(관리자가 풀 수 있는 쪽) */
    private static String status(Rating review, RatingContent content) {
        if (!review.isPublic()) {
            return "hidden";
        }
        return content == null || content.isPublic() ? "public" : "content_hidden";
    }
}
