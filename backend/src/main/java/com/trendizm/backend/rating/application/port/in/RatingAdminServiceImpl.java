package com.trendizm.backend.rating.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.rating.application.dto.RatingContentAdminSummaryResponse;
import com.trendizm.backend.rating.application.dto.RatingParticipantsResponse;
import com.trendizm.backend.rating.application.exception.RatingErrorCode;
import com.trendizm.backend.rating.application.port.RatingAdminService;
import com.trendizm.backend.rating.application.port.out.RatingContentRepository;
import com.trendizm.backend.rating.application.port.out.RatingRepository;
import com.trendizm.backend.rating.application.port.out.external.ReviewContentId;
import com.trendizm.backend.rating.application.port.out.external.SentimentCount;
import com.trendizm.backend.rating.domain.entity.RatingContent;
import com.trendizm.backend.rating.domain.enums.RatingContentCategory;
import com.trendizm.backend.rating.domain.enums.RatingContentVisibility;
import com.trendizm.backend.rating.domain.enums.Sentiment;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RatingAdminServiceImpl implements RatingAdminService {

    private static final Sort LATEST_FIRST = Sort.by(Sort.Direction.DESC, "id");

    /** getReviewContentIds가 쿼리 하나에 넘기는 후기 id 수 */
    static final int ID_CHUNK = 1_000;

    private final RatingContentRepository contentRepository;
    private final RatingRepository ratingRepository;

    /** 콘텐츠를 한 페이지 가져온 뒤 좋아요·싫어요 수를 한 번에 센다(쿼리 3번: 목록, 전체 수, 호불호 수) */
    @Override
    public PageResponse<RatingContentAdminSummaryResponse> getContents(String visibility, String category, String keyword,
                                                                       int page, int size) {
        Page<RatingContent> contents = findContents(parseVisibilities(visibility), parseCategory(category),
                keyword == null ? "" : keyword.strip(), PageRequest.of(page, size, LATEST_FIRST));
        Map<Long, long[]> counts = countSentiments(contents.map(RatingContent::getId).getContent());
        return PageResponse.from(contents, content -> toSummary(content, counts));
    }

    /** 사용자 화면의 "후기 많은 순"과 같은 조회를 쓴다 */
    @Override
    public List<RatingContentAdminSummaryResponse> getTopContents(int limit) {
        List<RatingContent> contents = contentRepository.findByVisibilityOrderByReviewCount(
                RatingContentVisibility.PUBLIC, null, null, null, PageRequest.of(0, limit)).getContent();
        Map<Long, long[]> counts = countSentiments(contents.stream().map(RatingContent::getId).toList());
        // 정렬이 참여자 많은 순이라 참여자가 없는 콘텐츠는 뒤에만 있다
        return contents.stream()
                .filter(content -> counts.containsKey(content.getId()))
                .map(content -> toSummary(content, counts))
                .toList();
    }

    /**
     * 후기 id를 ID_CHUNK개씩 나눠 조회한다. 대기 신고가 걸린 후기 수만큼 늘어날 수 있어,
     * PostgreSQL의 쿼리 하나당 파라미터 한계(32767개)를 넘지 않게 한다
     */
    @Override
    public Map<Long, Long> getReviewContentIds(Collection<Long> reviewIds, Collection<Long> contentIds) {
        Map<Long, Long> result = new HashMap<>();
        if (reviewIds.isEmpty() || contentIds.isEmpty()) {
            return result;
        }
        List<Long> ids = List.copyOf(reviewIds);
        for (int from = 0; from < ids.size(); from += ID_CHUNK) {
            List<Long> chunk = ids.subList(from, Math.min(from + ID_CHUNK, ids.size()));
            for (ReviewContentId row : ratingRepository.findReviewContentIds(chunk, contentIds)) {
                result.put(row.reviewId(), row.contentId());
            }
        }
        return result;
    }

    @Override
    public RatingParticipantsResponse getParticipants(Long contentId) {
        if (contentRepository.findById(contentId).isEmpty()) {
            throw new BusinessException(RatingErrorCode.RATING_CONTENT_NOT_FOUND);
        }
        return new RatingParticipantsResponse(
                ratingRepository.findPublicUserIdsByContentIdAndSentiment(contentId, Sentiment.LIKE),
                ratingRepository.findPublicUserIdsByContentIdAndSentiment(contentId, Sentiment.DISLIKE));
    }

    private Page<RatingContent> findContents(Collection<RatingContentVisibility> visibilities,
                                             RatingContentCategory category, String title, Pageable pageable) {
        // 빈 검색어는 모든 제목에 들어 있는 것으로 나오므로 아예 거르지 않는다
        if (category == null) {
            return title.isEmpty()
                    ? contentRepository.findByVisibilityIn(visibilities, pageable)
                    : contentRepository.findByVisibilityInAndTitleContainingIgnoreCase(visibilities, title, pageable);
        }
        return title.isEmpty()
                ? contentRepository.findByVisibilityInAndCategory(visibilities, category, pageable)
                : contentRepository.findByVisibilityInAndCategoryAndTitleContainingIgnoreCase(visibilities, category,
                        title, pageable);
    }

    /** 콘텐츠 id → {좋아요 수, 싫어요 수}. 공개 후기가 없는 콘텐츠는 결과에 없다 */
    private Map<Long, long[]> countSentiments(Collection<Long> contentIds) {
        Map<Long, long[]> counts = new HashMap<>();
        if (contentIds.isEmpty()) {
            return counts;
        }
        for (SentimentCount count : ratingRepository.countGroupByContentIdAndSentiment(contentIds)) {
            counts.computeIfAbsent(count.contentId(), id -> new long[2])
                    [count.sentiment() == Sentiment.LIKE ? 0 : 1] = count.count();
        }
        return counts;
    }

    private static RatingContentAdminSummaryResponse toSummary(RatingContent content, Map<Long, long[]> counts) {
        long[] count = counts.getOrDefault(content.getId(), new long[2]);
        return new RatingContentAdminSummaryResponse(
                content.getId(),
                content.getTitle(),
                content.getCategory().getSlug(),
                content.getCategory().getLabel(),
                content.getSubcategory().getLabel(),
                content.getStatusLabel(),
                content.getVisibility().name().toLowerCase(Locale.ROOT),
                count[0],
                count[1],
                content.getCreatedAt());
    }

    private static Collection<RatingContentVisibility> parseVisibilities(String visibility) {
        return switch (visibility == null ? "" : visibility.strip().toLowerCase(Locale.ROOT)) {
            case "all" -> List.of(RatingContentVisibility.values());
            case "public" -> List.of(RatingContentVisibility.PUBLIC);
            case "hidden" -> List.of(RatingContentVisibility.HIDDEN);
            default -> throw new BusinessException(RatingErrorCode.RATING_INVALID_VISIBILITY_FILTER);
        };
    }

    /** 비었으면 전체(null) */
    private static RatingContentCategory parseCategory(String category) {
        if (category == null || category.isBlank()) {
            return null;
        }
        return RatingContentCategory.fromSlug(category.strip().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new BusinessException(RatingErrorCode.RATING_INVALID_CATEGORY));
    }
}
