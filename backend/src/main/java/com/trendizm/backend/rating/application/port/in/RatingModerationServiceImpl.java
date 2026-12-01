package com.trendizm.backend.rating.application.port.in;

import com.trendizm.backend.rating.application.dto.RatingAccuseTarget;
import com.trendizm.backend.rating.application.port.RatingModerationService;
import com.trendizm.backend.rating.application.port.out.RatingContentRepository;
import com.trendizm.backend.rating.application.port.out.RatingRepository;
import com.trendizm.backend.rating.domain.entity.Rating;
import com.trendizm.backend.rating.domain.entity.RatingContent;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RatingModerationServiceImpl implements RatingModerationService {

    private final RatingRepository ratingRepository;
    private final RatingContentRepository contentRepository;

    /** 후기 → 콘텐츠 순으로 묶음 조회한다(쿼리 2번) */
    @Override
    public List<RatingAccuseTarget> getReviewTargets(Collection<Long> reviewIds) {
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
                    return new RatingAccuseTarget(review.getId(), review.getUserId(), review.getTitle(),
                            review.getBody(), content == null || content.isPublic() ? "public" : "content_hidden",
                            review.getContentId(), content == null ? null : content.getTitle(),
                            review.getSentiment().getSlug(), review.getUpdatedAt());
                })
                .toList();
    }
}
