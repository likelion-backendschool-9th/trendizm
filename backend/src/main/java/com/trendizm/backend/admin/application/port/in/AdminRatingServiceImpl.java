package com.trendizm.backend.admin.application.port.in;

import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.admin.application.dto.AdminRatingContentSummary;
import com.trendizm.backend.admin.application.dto.AdminRatingTrait;
import com.trendizm.backend.admin.application.dto.AdminRatingTraits;
import com.trendizm.backend.admin.application.port.AdminRatingService;
import com.trendizm.backend.admin.domain.enums.AccuseTargetType;
import com.trendizm.backend.admin.domain.enums.RatingTraitAttribute;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.member.application.dto.MemberProfileValueCount;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.rating.application.dto.RatingAccuseTarget;
import com.trendizm.backend.rating.application.dto.RatingContentAdminSummary;
import com.trendizm.backend.rating.application.dto.RatingParticipants;
import com.trendizm.backend.rating.application.port.RatingAdminService;
import com.trendizm.backend.rating.application.port.RatingModerationService;
import com.trendizm.backend.rating.application.port.RatingService;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminRatingServiceImpl implements AdminRatingService {

    /** 신고(accuses.target)에 저장된 평점 후기 테이블 이름 */
    private static final String REVIEW = AccuseTargetType.RATING_REVIEW.tableName();
    private static final List<String> TRAIT_CODES =
            Arrays.stream(RatingTraitAttribute.values()).map(RatingTraitAttribute::code).toList();
    /** 회원 수가 많은 값부터, 같으면 값 이름순(결과가 매번 같도록) */
    private static final Comparator<MemberProfileValueCount> MOST_CHOSEN =
            Comparator.comparingLong(MemberProfileValueCount::count).reversed()
                    .thenComparing(MemberProfileValueCount::value);

    private final RatingAdminService ratingAdminService;
    private final RatingModerationService ratingModerationService;
    private final RatingService ratingService;
    private final AccuseService accuseService;
    private final MemberService memberService;

    @Override
    public PageResponse<AdminRatingContentSummary> getContents(String visibility, String category, String keyword,
                                                               int page, int size) {
        PageResponse<RatingContentAdminSummary> contents =
                ratingAdminService.getContents(visibility, category, keyword, page, size);
        List<AdminRatingContentSummary> content = withOpenAccuses(contents.content());
        return new PageResponse<>(content, contents.page(), contents.size(), contents.totalElements(),
                contents.totalPages(), contents.hasNext());
    }

    @Override
    public List<AdminRatingContentSummary> getRanking() {
        return withOpenAccuses(ratingAdminService.getTopContents(RANKING_LIMIT));
    }

    @Override
    public AdminRatingTraits getTraits(Long contentId) {
        RatingParticipants participants = ratingAdminService.getParticipants(contentId);
        return new AdminRatingTraits(contentId, participants.likeUserIds().size(),
                participants.dislikeUserIds().size(), traits(participants.likeUserIds()),
                traits(participants.dislikeUserIds()));
    }

    @Override
    @Transactional
    public void changeContentVisibility(Long contentId, boolean hidden) {
        ratingService.changeContentVisibility(contentId, !hidden);
    }

    /**
     * 콘텐츠는 신고 대상이 아니라서 그 콘텐츠 후기에 걸린 처리 대기 신고를 센다.
     * 콘텐츠의 후기 id를 모두 모으는 대신, 대기 신고가 걸린 후기(관리자가 처리하므로 적다)를 먼저 찾고 그 후기의 콘텐츠로 묶는다
     */
    private List<AdminRatingContentSummary> withOpenAccuses(List<RatingContentAdminSummary> contents) {
        if (contents.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> byReview = accuseService.countAllOpenAccuses(REVIEW);
        Map<Long, Long> byContent = new HashMap<>();
        if (!byReview.isEmpty()) {
            Set<Long> contentIds = contents.stream().map(RatingContentAdminSummary::id).collect(Collectors.toSet());
            for (RatingAccuseTarget review : ratingModerationService.getReviewTargets(byReview.keySet())) {
                if (contentIds.contains(review.contentId())) {
                    byContent.merge(review.contentId(), byReview.get(review.id()), Long::sum);
                }
            }
        }
        return contents.stream()
                .map(content -> AdminRatingContentSummary.of(content, byContent.getOrDefault(content.id(), 0L)))
                .toList();
    }

    /** 항목마다 가장 많은 회원이 고른 값 하나. 답한 회원이 없는 항목도 줄은 남긴다 */
    private List<AdminRatingTrait> traits(Collection<Long> memberIds) {
        Map<String, MemberProfileValueCount> top = memberService.countProfileValues(memberIds, TRAIT_CODES).stream()
                .collect(Collectors.toMap(MemberProfileValueCount::attribute, count -> count,
                        (a, b) -> MOST_CHOSEN.compare(a, b) <= 0 ? a : b));
        return Arrays.stream(RatingTraitAttribute.values())
                .map(attribute -> {
                    MemberProfileValueCount count = top.get(attribute.code());
                    return count == null
                            ? new AdminRatingTrait(attribute.code(), attribute.label(), null, 0)
                            : new AdminRatingTrait(attribute.code(), attribute.label(), count.value(), count.count());
                })
                .toList();
    }
}
