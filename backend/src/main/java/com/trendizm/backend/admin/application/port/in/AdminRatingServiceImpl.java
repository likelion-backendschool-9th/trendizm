package com.trendizm.backend.admin.application.port.in;

import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.admin.application.dto.AdminRatingTraitResponse;
import com.trendizm.backend.admin.application.dto.AdminRatingsContentTraitsResponse;
import com.trendizm.backend.admin.application.dto.AdminRatingsContentsResponse;
import com.trendizm.backend.admin.application.dto.AdminRatingsRankingResponse;
import com.trendizm.backend.admin.application.port.AdminRatingService;
import com.trendizm.backend.admin.application.port.in.lib.AdminSearchKeyword;
import com.trendizm.backend.admin.domain.enums.AccuseTargetType;
import com.trendizm.backend.admin.domain.enums.RatingTraitAttribute;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.member.application.dto.MemberProfileValueCountResponse;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.rating.application.dto.RatingContentAdminSummaryResponse;
import com.trendizm.backend.rating.application.dto.RatingParticipantsResponse;
import com.trendizm.backend.rating.application.port.RatingAdminService;
import com.trendizm.backend.rating.application.port.RatingService;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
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
    private static final Comparator<MemberProfileValueCountResponse> MOST_CHOSEN =
            Comparator.comparingLong(MemberProfileValueCountResponse::count).reversed()
                    .thenComparing(MemberProfileValueCountResponse::value);

    private final RatingAdminService ratingAdminService;
    private final RatingService ratingService;
    private final AccuseService accuseService;
    private final MemberService memberService;

    @Override
    public PageResponse<AdminRatingsContentsResponse> getContents(String visibility, String category, String keyword,
                                                                  int page, int size) {
        PageResponse<RatingContentAdminSummaryResponse> contents =
                ratingAdminService.getContents(visibility, category, AdminSearchKeyword.strip(keyword), page, size);
        List<AdminRatingsContentsResponse> content = withOpenAccuses(contents.content(), AdminRatingsContentsResponse::of);
        return new PageResponse<>(content, contents.page(), contents.size(), contents.totalElements(),
                contents.totalPages(), contents.hasNext());
    }

    @Override
    public List<AdminRatingsRankingResponse> getRanking() {
        return withOpenAccuses(ratingAdminService.getTopContents(RANKING_LIMIT), AdminRatingsRankingResponse::of);
    }

    @Override
    public AdminRatingsContentTraitsResponse getTraits(Long contentId) {
        RatingParticipantsResponse participants = ratingAdminService.getParticipants(contentId);
        return new AdminRatingsContentTraitsResponse(contentId, participants.likeUserIds().size(),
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
     * 대기 신고가 걸린 후기 id(관리자가 처리하므로 보통 적다)를 받아, 이 페이지의 콘텐츠에 속한 것만 rating에서 콘텐츠 id로 바꾼다.
     * rating은 후기 id·콘텐츠 id 두 칼럼만 읽고, 후기 id가 많으면 나눠 조회한다(#170 리뷰).
     * row는 URL별 응답의 of(콘텐츠, 처리 대기 신고 수)다
     */
    private <R> List<R> withOpenAccuses(List<RatingContentAdminSummaryResponse> contents,
                                        BiFunction<RatingContentAdminSummaryResponse, Long, R> row) {
        if (contents.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> byReview = accuseService.countAllOpenAccuses(REVIEW);
        Map<Long, Long> byContent = new HashMap<>();
        if (!byReview.isEmpty()) {
            List<Long> contentIds = contents.stream().map(RatingContentAdminSummaryResponse::id).toList();
            ratingAdminService.getReviewContentIds(byReview.keySet(), contentIds)
                    .forEach((reviewId, contentId) -> byContent.merge(contentId, byReview.get(reviewId), Long::sum));
        }
        return contents.stream()
                .map(content -> row.apply(content, byContent.getOrDefault(content.id(), 0L)))
                .toList();
    }

    /** 항목마다 가장 많은 회원이 고른 값 하나. 답한 회원이 없는 항목도 줄은 남긴다 */
    private List<AdminRatingTraitResponse> traits(Collection<Long> memberIds) {
        Map<String, MemberProfileValueCountResponse> top = memberService.countProfileValues(memberIds, TRAIT_CODES).stream()
                .collect(Collectors.toMap(MemberProfileValueCountResponse::attribute, count -> count,
                        (a, b) -> MOST_CHOSEN.compare(a, b) <= 0 ? a : b));
        return Arrays.stream(RatingTraitAttribute.values())
                .map(attribute -> {
                    MemberProfileValueCountResponse count = top.get(attribute.code());
                    return count == null
                            ? new AdminRatingTraitResponse(attribute.code(), attribute.label(), null, 0)
                            : new AdminRatingTraitResponse(attribute.code(), attribute.label(), count.value(), count.count());
                })
                .toList();
    }
}
