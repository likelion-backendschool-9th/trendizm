package com.trendizm.backend.rating.application.port.in;

import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.rating.application.dto.RatingAudienceResponse;
import com.trendizm.backend.rating.application.dto.RatingReviewsMeResponse;
import com.trendizm.backend.rating.application.dto.RatingReviewsResponse;
import com.trendizm.backend.rating.application.dto.RatingsResponse;
import com.trendizm.backend.rating.application.dto.command.RatingAudienceQuery;
import com.trendizm.backend.rating.application.dto.command.RatingContentQuery;
import com.trendizm.backend.rating.application.dto.RatingResponse;
import com.trendizm.backend.rating.application.dto.RatingContentSummaryResponse;
import com.trendizm.backend.rating.application.dto.command.RatingReviewQuery;
import com.trendizm.backend.rating.application.dto.RatingReviewResponse;
import com.trendizm.backend.rating.application.dto.command.RegisterRatingContentCommand;
import com.trendizm.backend.rating.application.dto.command.SaveRatingReviewCommand;
import com.trendizm.backend.rating.application.dto.SentimentStatsResponse;
import com.trendizm.backend.rating.application.exception.RatingErrorCode;
import com.trendizm.backend.member.application.dto.MemberResponse;
import com.trendizm.backend.member.application.dto.MemberProfileValueCountResponse;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.point.application.port.PointService;
import com.trendizm.backend.rating.application.port.RatingContentSort;
import com.trendizm.backend.rating.application.port.RatingService;
import com.trendizm.backend.rating.application.port.ReviewSort;
import com.trendizm.backend.rating.application.port.out.RatingContentRepository;
import com.trendizm.backend.rating.application.port.out.RatingLikeRepository;
import com.trendizm.backend.rating.application.port.out.external.ReviewLikeCount;
import com.trendizm.backend.rating.application.port.out.RatingRepository;
import com.trendizm.backend.rating.application.port.out.external.SentimentCount;
import com.trendizm.backend.rating.domain.entity.Rating;
import com.trendizm.backend.rating.domain.entity.RatingContent;
import com.trendizm.backend.rating.domain.enums.AudienceTrait;
import com.trendizm.backend.rating.domain.enums.RatingContentExtraKey;
import com.trendizm.backend.rating.domain.enums.RatingContentStatus;
import com.trendizm.backend.rating.domain.enums.RatingContentSubcategory;
import com.trendizm.backend.rating.domain.enums.RatingContentVisibility;
import com.trendizm.backend.rating.domain.enums.RatingStatus;
import com.trendizm.backend.rating.domain.enums.Sentiment;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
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
public class RatingServiceImpl implements RatingService {

    /** 후기를 처음 작성하면 주는 포인트 (팀 결정 11/20) */
    static final int REVIEW_REWARD_POINT = 10;

    /** 목록 카드에 보여 줄 호/불호별 미리보기 후기 수 */
    static final int PREVIEW_SIZE = 2;

    /** 탈퇴했거나 찾을 수 없는 회원의 닉네임 자리에 보여 줄 이름 */
    static final String UNKNOWN_AUTHOR = "탈퇴한 회원";

    private static final RatingContentVisibility PUBLIC = RatingContentVisibility.PUBLIC;

    /** 공통 특성을 보여 주는 최소 회원 수. 이보다 적으면 특성으로 회원이 짐작될 수 있어 값을 숨긴다 */
    static final int AUDIENCE_MIN_PARTICIPANTS = 5;

    /** 공통 특성으로 보여 줄 값을 고른 최소 회원 수. 한 명만 고른 값은 공통이라고 보기 어려워 숨긴다 */
    static final int AUDIENCE_MIN_SHARED = 2;

    private static final List<String> AUDIENCE_CODES =
            Arrays.stream(AudienceTrait.values()).map(AudienceTrait::code).toList();

    /** 회원 수가 많은 값부터, 같으면 값 이름순(결과가 매번 같도록). 관리자 평점 관리의 특성과 같은 기준 */
    private static final Comparator<MemberProfileValueCountResponse> MOST_CHOSEN =
            Comparator.comparingLong(MemberProfileValueCountResponse::count).reversed()
                    .thenComparing(MemberProfileValueCountResponse::value);

    private final RatingContentRepository contentRepository;
    private final RatingRepository ratingRepository;
    private final RatingLikeRepository likeRepository;
    private final MemberService memberService;
    private final PointService pointService;
    /** "내가 신고했는지"를 후기 응답에 채울 때와, 숨긴 후기의 신고를 닫을 때 쓴다. 호출 방향은 rating → accuse만이다 */
    private final AccuseService accuseService;

    @Override
    public PageResponse<RatingsResponse> getContents(RatingContentQuery query) {
        Page<RatingContent> contents = query.sort() == RatingContentSort.LATEST
                ? findPublicContents(query, PageRequest.of(query.page(), query.size(), Sort.by(Sort.Direction.DESC, "id")))
                : findPublicContentsByAggregate(query, PageRequest.of(query.page(), query.size()));
        List<Long> contentIds = contents.map(RatingContent::getId).getContent();
        Map<Long, SentimentStatsResponse> stats = statsByContentId(contentIds);
        Map<Long, Map<Sentiment, List<RatingReviewResponse>>> previews = previewsByContentId(contentIds);
        return PageResponse.from(contents, content -> {
            Map<Sentiment, List<RatingReviewResponse>> byContent = previews.getOrDefault(content.getId(), Map.of());
            return RatingsResponse.from(content)
                    .withStats(stats.getOrDefault(content.getId(), SentimentStatsResponse.EMPTY))
                    .withPreviews(byContent.getOrDefault(Sentiment.LIKE, List.of()),
                            byContent.getOrDefault(Sentiment.DISLIKE, List.of()));
        });
    }

    @Override
    public List<RatingContentSummaryResponse> getPublicContents(List<Long> contentIds) {
        if (contentIds.isEmpty()) {
            return List.of();
        }
        Map<Long, RatingContent> found = contentRepository
                .findByIdInAndVisibility(contentIds, RatingContentVisibility.PUBLIC).stream()
                .collect(Collectors.toMap(RatingContent::getId, Function.identity()));
        List<RatingContent> contents = contentIds.stream().distinct().map(found::get).filter(Objects::nonNull).toList();
        Map<Long, SentimentStatsResponse> stats = statsByContentId(contents.stream().map(RatingContent::getId).toList());
        return contents.stream()
                .map(content -> RatingContentSummaryResponse.from(content)
                        .withStats(stats.getOrDefault(content.getId(), SentimentStatsResponse.EMPTY)))
                .toList();
    }

    @Override
    public RatingResponse getContent(Long contentId) {
        return toResponse(getPublicContent(contentId));
    }

    @Override
    @Transactional
    public RatingResponse registerContent(RegisterRatingContentCommand command) {
        RatingContentSubcategory subcategory = RatingContentSubcategory.fromSlug(command.subcategory())
                .orElseThrow(() -> new BusinessException(RatingErrorCode.RATING_INVALID_CATEGORY));
        RatingContentStatus status = RatingContentStatus.fromSlug(command.status())
                .orElseThrow(() -> new BusinessException(RatingErrorCode.RATING_INVALID_STATUS));
        if (command.extra() != null
                && !command.extra().keySet().stream().allMatch(key -> RatingContentExtraKey.isAllowed(subcategory, key))) {
            throw new BusinessException(RatingErrorCode.RATING_INVALID_EXTRA_KEY);
        }
        RatingContent content = contentRepository.save(RatingContent.create(subcategory, status,
                command.title(), command.description(), command.imageUrl(), command.ageRating(),
                command.releasedAt(), command.extra()));
        return toResponse(content);
    }

    @Override
    @Transactional
    public void changeContentVisibility(Long contentId, boolean visible) {
        RatingContent content = contentRepository.findById(contentId)
                .orElseThrow(() -> new BusinessException(RatingErrorCode.RATING_CONTENT_NOT_FOUND));
        content.changeVisibility(visible ? RatingContentVisibility.PUBLIC : RatingContentVisibility.HIDDEN);
    }

    @Override
    @Transactional
    public Optional<Long> changeReviewVisibility(Long reviewId, boolean visible) {
        // 없는 후기인지 먼저 본다. 작성자는 바뀌지 않는 값이라 잠그지 않고 한 번만 읽는다
        Long authorId = ratingRepository.findById(reviewId).map(Rating::getUserId)
                .orElseThrow(() -> new BusinessException(RatingErrorCode.RATING_REVIEW_NOT_FOUND));
        if (!visible) {
            // 신고를 먼저 닫는다(잠금 순서: 신고 → 대상, 자동 숨김과 같음)
            accuseService.closeOpenAccuses(Rating.TABLE_NAME, reviewId, "hidden");
        }
        // 바뀐 행이 없으면 이미 그 상태다(다른 처리가 먼저 숨김)
        boolean changed = ratingRepository.updateStatus(reviewId, visible ? RatingStatus.PUBLIC : RatingStatus.HIDDEN) == 1;
        return changed && !visible ? Optional.of(authorId) : Optional.empty();
    }

    /**
     * 공개 후기를 남긴 회원 중 탈퇴하지 않은 회원만 센다(countProfileValues도 탈퇴 회원은 세지 않는다).
     * 사용자화 정보는 후기를 쓸 때가 아니라 지금 값으로 센다(회원이 마이페이지에서 바꾸면 바로 반영)
     */
    @Override
    public RatingAudienceResponse getAudience(RatingAudienceQuery query) {
        getPublicContent(query.contentId());
        List<Long> userIds =
                ratingRepository.findPublicUserIdsByContentIdAndSentiment(query.contentId(), query.sentiment());
        List<Long> reviewers = memberService.findNotWithdrawnMemberIds(userIds);
        boolean enough = reviewers.size() >= AUDIENCE_MIN_PARTICIPANTS;
        Map<String, MemberProfileValueCountResponse> top = !enough ? Map.of()
                : memberService.countProfileValues(reviewers, AUDIENCE_CODES).stream()
                        .filter(count -> count.count() >= AUDIENCE_MIN_SHARED)
                        .collect(Collectors.toMap(MemberProfileValueCountResponse::attribute, count -> count,
                                (a, b) -> MOST_CHOSEN.compare(a, b) <= 0 ? a : b));
        List<RatingAudienceResponse.Trait> traits = Arrays.stream(AudienceTrait.values())
                .map(trait -> {
                    MemberProfileValueCountResponse count = top.get(trait.code());
                    return new RatingAudienceResponse.Trait(trait.code(), trait.label(), count == null ? null : count.value());
                })
                .toList();
        return new RatingAudienceResponse(reviewers.size(), AUDIENCE_MIN_PARTICIPANTS, enough, traits);
    }

    @Override
    public PageResponse<RatingReviewsResponse> getReviews(RatingReviewQuery query) {
        getPublicContent(query.contentId());
        Page<Rating> reviews = findReviews(query);
        return PageResponse.from(reviews,
                reviewResponses(reviews.getContent(), query.viewerId()).andThen(RatingReviewsResponse::of));
    }

    @Override
    public Optional<RatingReviewsMeResponse> getMyReview(Long contentId, Long userId) {
        getPublicContent(contentId);
        return ratingRepository.findByContentIdAndUserId(contentId, userId)
                .map(review -> RatingReviewsMeResponse.of(reviewResponses(List.of(review), userId).apply(review)));
    }

    @Override
    @Transactional
    public RatingReviewsResponse.Save saveReview(SaveRatingReviewCommand command) {
        RatingContent content = getPublicContent(command.contentId());
        // 출시 예정 콘텐츠는 아직 보지 않은 것이라 후기를 받지 않는다(#272). 새로 쓰기와 수정 모두 막는다
        if (content.getStatus() == RatingContentStatus.UPCOMING) {
            throw new BusinessException(RatingErrorCode.RATING_CONTENT_NOT_RELEASED);
        }
        // 값 검사(별점 1~5 등)는 엔티티가 한다. 네이티브 INSERT 전에 같은 검사를 거치도록 먼저 만들어 본다
        Rating checked = Rating.create(command.contentId(), command.userId(), command.sentiment(), command.score(),
                command.title(), command.body(), command.progress(), command.warning());

        // 동시에 처음 작성해도 한 줄만 생기도록, 없을 때만 넣고 결과로 새로 만들었는지 판단한다
        boolean created = ratingRepository.insertIfAbsent(checked.getContentId(), checked.getUserId(),
                checked.getSentiment().name(), checked.getScore(), checked.getTitle(), checked.getBody(),
                checked.getProgress(), checked.getWarning()) == 1;
        Rating review = ratingRepository.findByContentIdAndUserId(command.contentId(), command.userId())
                .orElseThrow(() -> new IllegalStateException("저장한 후기를 찾을 수 없습니다."));
        if (!created) {
            if (!review.isPublic()) {
                throw new BusinessException(RatingErrorCode.RATING_REVIEW_HIDDEN);
            }
            review.update(checked.getSentiment(), checked.getScore(), checked.getTitle(), checked.getBody(),
                    checked.getProgress(), checked.getWarning());
            // updated_at은 flush할 때 채워지므로, 응답에 새 수정 시각이 나가도록 먼저 반영한다
            ratingRepository.flush();
        }

        int reward = 0;
        if (created) {
            // rewardForReview는 같은 후기에 한 번만 지급한다
            pointService.rewardForReview(command.userId(), review.getId(), REVIEW_REWARD_POINT);
            reward = REVIEW_REWARD_POINT;
        }
        RatingReviewResponse response = reviewResponses(List.of(review), command.userId()).apply(review);
        return new RatingReviewsResponse.Save(response, created, reward);
    }

    @Override
    @Transactional
    public void likeReview(Long reviewId, Long userId) {
        Rating review = ratingRepository.findById(reviewId)
                .filter(Rating::isPublic)
                .orElseThrow(() -> new BusinessException(RatingErrorCode.RATING_REVIEW_NOT_FOUND));
        boolean contentPublic = contentRepository.findById(review.getContentId())
                .map(RatingContent::isPublic)
                .orElse(false);
        if (!contentPublic) {
            throw new BusinessException(RatingErrorCode.RATING_REVIEW_NOT_FOUND);
        }
        likeRepository.insertIfAbsent(reviewId, userId);
    }

    @Override
    @Transactional
    public void unlikeReview(Long reviewId, Long userId) {
        likeRepository.deleteByRatingIdAndUserId(reviewId, userId);
    }

    private Page<Rating> findReviews(RatingReviewQuery query) {
        ReviewSort sort = query.sort() == null ? ReviewSort.LATEST : query.sort();
        if (sort == ReviewSort.LIKES) {
            // 공감 수 정렬은 쿼리 안에서 하므로 pageable에는 정렬을 넣지 않는다
            Pageable pageable = PageRequest.of(query.page(), query.size());
            return query.sentiment() == null
                    ? ratingRepository.findByContentIdOrderByLikes(query.contentId(), pageable)
                    : ratingRepository.findByContentIdAndSentimentOrderByLikes(
                            query.contentId(), query.sentiment(), pageable);
        }
        Pageable pageable = PageRequest.of(query.page(), query.size(), toSort(sort));
        return query.sentiment() == null
                ? ratingRepository.findByContentIdAndStatus(query.contentId(), RatingStatus.PUBLIC, pageable)
                : ratingRepository.findByContentIdAndStatusAndSentiment(
                        query.contentId(), RatingStatus.PUBLIC, query.sentiment(), pageable);
    }

    /** 후기들을 응답으로 바꾸는 함수. 작성자 닉네임·공감 수·보는 사람이 공감했는지를 한 번에 조회해 둔다 */
    private Function<Rating, RatingReviewResponse> reviewResponses(List<Rating> reviews, Long viewerId) {
        if (reviews.isEmpty()) {
            return RatingReviewResponse::from;
        }
        List<Long> reviewIds = reviews.stream().map(Rating::getId).toList();
        Map<Long, String> authors = nicknames(reviews.stream().map(Rating::getUserId).toList());
        Map<Long, Long> likeCounts = likeRepository.countGroupByRatingId(reviewIds).stream()
                .collect(Collectors.toMap(ReviewLikeCount::ratingId, ReviewLikeCount::count));
        Set<Long> likedByViewer = viewerId == null
                ? Set.of()
                : new HashSet<>(likeRepository.findLikedRatingIds(viewerId, reviewIds));
        // 내 후기는 신고할 수 없으니 신고 여부 조회에서 뺀다
        List<Long> othersReviewIds = reviews.stream()
                .filter(review -> !review.getUserId().equals(viewerId))
                .map(Rating::getId)
                .toList();
        Set<Long> accused = accuseService.getAccusedTargetIds(Rating.TABLE_NAME, othersReviewIds, viewerId);
        return review -> RatingReviewResponse.from(review)
                .withAuthor(authors.get(review.getUserId()))
                .withMine(review.getUserId().equals(viewerId))
                .withLikes(likeCounts.getOrDefault(review.getId(), 0L), likedByViewer.contains(review.getId()))
                .withAccusedByMe(accused.contains(review.getId()));
    }

    private RatingContent getPublicContent(Long contentId) {
        return contentRepository.findById(contentId)
                .filter(RatingContent::isPublic)
                .orElseThrow(() -> new BusinessException(RatingErrorCode.RATING_CONTENT_NOT_FOUND));
    }

    private static Sort toSort(ReviewSort sort) {
        Sort latest = Sort.by(Sort.Direction.DESC, "id");
        return switch (sort) {
            case LATEST -> latest;
            case SCORE_HIGH -> Sort.by(Sort.Direction.DESC, "score").and(latest);
            case SCORE_LOW -> Sort.by(Sort.Direction.ASC, "score").and(latest);
            case LIKES -> throw new IllegalArgumentException("LIKES는 공감 수 정렬 쿼리로 조회한다");
        };
    }

    /** 회원 id → 닉네임. 탈퇴했거나 없는 회원은 UNKNOWN_AUTHOR */
    private Map<Long, String> nicknames(Collection<Long> userIds) {
        Set<Long> ids = new HashSet<>(userIds);
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, MemberResponse> members = memberService.getMembers(ids);
        return ids.stream().collect(Collectors.toMap(Function.identity(), id -> displayName(members.get(id))));
    }

    private static String displayName(MemberResponse member) {
        return member == null || member.withdrawn() ? UNKNOWN_AUTHOR : member.nickname();
    }

    /** 후기 수·호불호 수·평균 별점으로 정렬한 목록. 대분류·소분류가 맞지 않으면 RATING_CATEGORY_MISMATCH */
    private Page<RatingContent> findPublicContentsByAggregate(RatingContentQuery query, Pageable pageable) {
        if (query.category() != null && query.subcategory() != null
                && query.subcategory().getCategory() != query.category()) {
            throw new BusinessException(RatingErrorCode.RATING_CATEGORY_MISMATCH);
        }
        return switch (query.sort()) {
            case REVIEWS -> contentRepository.findByVisibilityOrderByReviewCount(
                    PUBLIC, query.category(), query.subcategory(), query.status(), pageable);
            case LIKES -> contentRepository.findByVisibilityOrderBySentimentCount(
                    PUBLIC, query.category(), query.subcategory(), query.status(), Sentiment.LIKE, pageable);
            case DISLIKES -> contentRepository.findByVisibilityOrderBySentimentCount(
                    PUBLIC, query.category(), query.subcategory(), query.status(), Sentiment.DISLIKE, pageable);
            case SCORE -> contentRepository.findByVisibilityOrderByAverageScore(
                    PUBLIC, query.category(), query.subcategory(), query.status(), pageable);
            case LATEST -> throw new IllegalArgumentException("LATEST는 findPublicContents로 조회한다");
        };
    }

    /** 콘텐츠별·호불호별 미리보기 후기 (공감 많은 순 PREVIEW_SIZE개). 작성자 닉네임과 공감 수도 함께 채운다 */
    private Map<Long, Map<Sentiment, List<RatingReviewResponse>>> previewsByContentId(List<Long> contentIds) {
        if (contentIds.isEmpty()) {
            return Map.of();
        }
        List<Rating> top = new ArrayList<>(ratingRepository.findTopLikedByContentIds(contentIds, PREVIEW_SIZE));
        Function<Rating, RatingReviewResponse> toResponse = reviewResponses(top, null);
        Map<Long, Map<Sentiment, List<RatingReviewResponse>>> result = new HashMap<>();
        top.stream()
                .map(toResponse)
                // 쿼리 결과 순서는 보장되지 않으므로 공감 많은 순, 같으면 최신 후기 순으로 다시 정렬한다
                .sorted(Comparator.comparingLong(RatingReviewResponse::likeCount).reversed()
                        .thenComparing(RatingReviewResponse::id, Comparator.reverseOrder()))
                .forEach(review -> result.computeIfAbsent(review.contentId(), id -> new EnumMap<>(Sentiment.class))
                        .computeIfAbsent(Sentiment.fromSlug(review.sentiment().slug()).orElseThrow(),
                                sentiment -> new ArrayList<>())
                        .add(review));
        return result;
    }

    private Page<RatingContent> findPublicContents(RatingContentQuery query, Pageable pageable) {
        if (query.subcategory() != null) {
            if (query.category() != null && query.subcategory().getCategory() != query.category()) {
                throw new BusinessException(RatingErrorCode.RATING_CATEGORY_MISMATCH);
            }
            return query.status() == null
                    ? contentRepository.findByVisibilityAndSubcategory(PUBLIC, query.subcategory(), pageable)
                    : contentRepository.findByVisibilityAndSubcategoryAndStatus(
                            PUBLIC, query.subcategory(), query.status(), pageable);
        }
        if (query.category() != null) {
            return query.status() == null
                    ? contentRepository.findByVisibilityAndCategory(PUBLIC, query.category(), pageable)
                    : contentRepository.findByVisibilityAndCategoryAndStatus(
                            PUBLIC, query.category(), query.status(), pageable);
        }
        return query.status() == null
                ? contentRepository.findByVisibility(PUBLIC, pageable)
                : contentRepository.findByVisibilityAndStatus(PUBLIC, query.status(), pageable);
    }

    private RatingResponse toResponse(RatingContent content) {
        return RatingResponse.from(content)
                .withStats(statsByContentId(List.of(content.getId())).getOrDefault(content.getId(), SentimentStatsResponse.EMPTY));
    }

    /** 콘텐츠 id → 호/불호 집계. 후기가 없는 콘텐츠는 결과에 없다 */
    private Map<Long, SentimentStatsResponse> statsByContentId(Collection<Long> contentIds) {
        if (contentIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, SentimentCount> likes = new HashMap<>();
        Map<Long, SentimentCount> dislikes = new HashMap<>();
        for (SentimentCount count : ratingRepository.countGroupByContentIdAndSentiment(contentIds)) {
            (count.sentiment() == Sentiment.LIKE ? likes : dislikes).put(count.contentId(), count);
        }
        Map<Long, SentimentStatsResponse> stats = new HashMap<>();
        for (Long contentId : contentIds) {
            SentimentCount like = likes.get(contentId);
            SentimentCount dislike = dislikes.get(contentId);
            if (like == null && dislike == null) {
                continue;
            }
            stats.put(contentId, SentimentStatsResponse.of(
                    like == null ? 0 : like.count(),
                    dislike == null ? 0 : dislike.count(),
                    like == null ? null : like.averageScore(),
                    dislike == null ? null : dislike.averageScore()));
        }
        return stats;
    }
}
