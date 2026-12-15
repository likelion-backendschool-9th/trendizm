package com.trendizm.backend.admin.application.port.in;

import com.trendizm.backend.accuse.application.dto.AccuseDetailResponse;
import com.trendizm.backend.accuse.application.dto.AccuseTargetSummaryResponse;
import com.trendizm.backend.accuse.application.dto.AdminAccusesAutoHideResponse;
import com.trendizm.backend.accuse.application.dto.ClosedAccuseSummaryResponse;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.admin.application.dto.AdminAccuseRecommendationResponse;
import com.trendizm.backend.admin.application.dto.AdminAccuseResponse;
import com.trendizm.backend.admin.application.dto.AdminAccusesResponse;
import com.trendizm.backend.admin.application.exception.AdminErrorCode;
import com.trendizm.backend.admin.application.port.AdminAccuseService;
import com.trendizm.backend.admin.domain.enums.AccuseTargetType;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.item.application.dto.ItemAccuseTargetResponse;
import com.trendizm.backend.item.application.port.ItemModerationService;
import com.trendizm.backend.lookup.application.dto.MemeAccuseTargetResponse;
import com.trendizm.backend.lookup.application.port.MemeModerationService;
import com.trendizm.backend.member.application.dto.MemberResponse;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.rating.application.dto.RatingAccuseTargetResponse;
import com.trendizm.backend.rating.application.port.RatingModerationService;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminAccuseServiceImpl implements AdminAccuseService {

    /** 탈퇴했거나 찾을 수 없는 회원의 닉네임 자리에 보여 줄 이름 */
    static final String UNKNOWN_MEMBER = "탈퇴한 회원";

    private final AccuseService accuseService;
    private final MemeModerationService memeModerationService;
    private final ItemModerationService itemModerationService;
    private final RatingModerationService ratingModerationService;
    private final MemberService memberService;

    /** 신고 묶음(accuse) → 대상 종류별 대상 내용(각 도메인) → 작성자 닉네임(member) 순으로 붙인다 */
    @Override
    public PageResponse<AdminAccusesResponse> getAccuses(Collection<String> types, String status, int days,
                                                         int page, int size) {
        List<AccuseTargetType> targetTypes = parseTypes(types);
        boolean open = parseOpen(status);
        List<String> tables = targetTypes.stream().map(AccuseTargetType::tableName).toList();

        PageResponse<Row> rows = open
                ? map(accuseService.getOpenAccuseSummaries(tables, page, size), AdminAccuseServiceImpl::toRow)
                : map(accuseService.getClosedAccuseSummaries(tables, LocalDateTime.now().minusDays(days), page, size),
                        AdminAccuseServiceImpl::toRow);
        Map<Key, TargetInfo> targets = loadTargets(rows.content().stream().map(Row::key).toList());
        Map<Long, MemberResponse> authors = members(targets.values().stream().map(TargetInfo::authorId).toList());
        return map(rows, row -> toSummary(row, targets.get(row.key()), authors));
    }

    @Override
    public List<AdminAccuseResponse> getAccuseDetails(String type, Long targetId, String status) {
        AccuseTargetType targetType = parseType(type);
        List<AccuseDetailResponse> accuses = parseOpen(status)
                ? accuseService.getOpenAccuses(targetType.tableName(), targetId)
                : accuseService.getClosedAccuses(targetType.tableName(), targetId);
        Map<Long, MemberResponse> reporters = members(accuses.stream().map(AccuseDetailResponse::userId).toList());
        return accuses.stream()
                .map(accuse -> new AdminAccuseResponse(accuse.id(), accuse.reason(), accuse.description(),
                        accuse.targetContent(), accuse.userId(), nickname(reporters, accuse.userId()), accuse.createdAt(),
                        accuse.closedAt(), accuse.closeAction()))
                .toList();
    }

    @Override
    @Transactional
    public void dismiss(String type, Long targetId) {
        if (accuseService.closeOpenAccuses(parseType(type).tableName(), targetId, "dismissed") == 0) {
            throw new BusinessException(AdminErrorCode.ADMIN_ACCUSE_NOT_FOUND);
        }
    }

    /** 목록의 한 대상. 테이블이 다르면 id가 같아도 다른 대상이다 */
    private record Key(AccuseTargetType type, Long targetId) {
    }

    /** accuse가 준 신고 묶음 하나. 처리 대기·처리됨을 같은 모양으로 다룬다. editedSince보다 늦게 고쳐진 대상은 "신고 후 수정됨"이다 */
    private record Row(Key key, long count, Map<String, Long> reasonCounts, LocalDateTime lastAt,
                       LocalDateTime editedSince, String closeAction) {
    }

    /** 도메인마다 다른 대상 정보를 한 모양으로 */
    private record TargetInfo(Long authorId, String title, String text, String status, Long contextId,
                              String contextTitle, String contextUrl, boolean contextHidden,
                              LocalDateTime updatedAt, String warning,
                              AdminAccuseRecommendationResponse recommendation) {
    }

    private static Row toRow(AccuseTargetSummaryResponse summary) {
        return new Row(new Key(typeOf(summary.target()), summary.targetId()), summary.openCount(),
                summary.reasonCounts(), summary.lastAccusedAt(), summary.firstAccusedAt(), null);
    }

    private static Row toRow(ClosedAccuseSummaryResponse summary) {
        return new Row(new Key(typeOf(summary.target()), summary.targetId()), summary.closedCount(),
                summary.reasonCounts(), summary.lastClosedAt(), summary.lastClosedAt(), summary.closeAction());
    }

    /** accuse는 요청한 테이블의 신고만 주므로 모르는 테이블 이름은 나오지 않는다 */
    private static AccuseTargetType typeOf(String tableName) {
        return AccuseTargetType.fromTableName(tableName)
                .orElseThrow(() -> new IllegalStateException("모르는 신고 대상 테이블입니다: " + tableName));
    }

    /** 대상 종류마다 한 번씩 묶음 조회한다(한 페이지에 종류 수만큼, 종류마다 도메인 쿼리 1~3번) */
    private Map<Key, TargetInfo> loadTargets(Collection<Key> keys) {
        Map<AccuseTargetType, List<Long>> idsByType = keys.stream()
                .collect(Collectors.groupingBy(Key::type, Collectors.mapping(Key::targetId, Collectors.toList())));
        Map<Key, TargetInfo> targets = new HashMap<>();
        idsByType.forEach((type, ids) -> {
            switch (type) {
                case MEME -> memeModerationService.getMemeTargets(ids)
                        .forEach(target -> targets.put(new Key(type, target.id()), memeInfo(target, true)));
                case MEME_INTERPRETATION -> memeModerationService.getInterpretationTargets(ids)
                        .forEach(target -> targets.put(new Key(type, target.id()), memeInfo(target, false)));
                case MEME_COMMENT -> memeModerationService.getCommentTargets(ids)
                        .forEach(target -> targets.put(new Key(type, target.id()), memeInfo(target, false)));
                case ITEM_QUESTION -> itemModerationService.getQuestionTargets(ids)
                        .forEach(target -> targets.put(new Key(type, target.id()), itemInfo(target)));
                case ITEM_RECOMMENDATION -> itemModerationService.getRecommendationTargets(ids)
                        .forEach(target -> targets.put(new Key(type, target.id()), itemInfo(target)));
                case ITEM_COMMENT -> itemModerationService.getCommentTargets(ids)
                        .forEach(target -> targets.put(new Key(type, target.id()), itemInfo(target)));
                case RATING_REVIEW -> ratingModerationService.getReviewTargets(ids)
                        .forEach(target -> targets.put(new Key(type, target.id()), ratingInfo(target)));
            }
        });
        return targets;
    }

    /** 문서는 제목을 title로, 의견·댓글은 내용을 text로 둔다 */
    private static TargetInfo memeInfo(MemeAccuseTargetResponse target, boolean document) {
        return new TargetInfo(target.authorId(), document ? target.text() : null, document ? null : target.text(),
                target.status(), target.memeId(), target.word(), target.sourceUrl(), false, target.updatedAt(), null,
                null);
    }

    private static TargetInfo itemInfo(ItemAccuseTargetResponse target) {
        return new TargetInfo(target.authorId(), target.title(), target.text(), target.status(), target.questionId(),
                target.questionTitle(), null, target.questionHidden(), target.updatedAt(), null,
                recommendation(target.recommendation()));
    }

    private static AdminAccuseRecommendationResponse recommendation(ItemAccuseTargetResponse.Recommendation recommendation) {
        return recommendation == null ? null : new AdminAccuseRecommendationResponse(recommendation.seller(),
                recommendation.linkUrl(), recommendation.imageUrl(), recommendation.adDisclosures());
    }

    private static TargetInfo ratingInfo(RatingAccuseTargetResponse target) {
        return new TargetInfo(target.authorId(), target.title(), target.text(), target.status(), target.contentId(),
                target.contentTitle(), null, false, target.updatedAt(), target.warning(), null);
    }

    private static AdminAccusesResponse toSummary(Row row, TargetInfo info, Map<Long, MemberResponse> authors) {
        AccuseTargetType type = row.key().type();
        boolean edited = info != null && info.updatedAt() != null && row.editedSince() != null
                && info.updatedAt().isAfter(row.editedSince());
        return new AdminAccusesResponse(
                type.slug(),
                type.getLabel(),
                row.key().targetId(),
                row.count(),
                row.reasonCounts(),
                row.lastAt(),
                row.closeAction(),
                info == null ? null : info.authorId(),
                info == null ? null : nickname(authors, info.authorId()),
                info == null ? null : info.title(),
                info == null ? null : info.text(),
                info == null ? null : info.status(),
                info == null ? null : info.contextId(),
                info == null ? null : info.contextTitle(),
                info == null ? null : info.contextUrl(),
                info != null && info.contextHidden(),
                edited,
                info == null ? null : info.warning(),
                info == null ? null : info.recommendation());
    }

    private Map<Long, MemberResponse> members(Collection<Long> memberIds) {
        Set<Long> ids = memberIds.stream().filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        return ids.isEmpty() ? Map.of() : memberService.getMembers(ids);
    }

    private static String nickname(Map<Long, MemberResponse> members, Long memberId) {
        MemberResponse member = memberId == null ? null : members.get(memberId);
        return member == null || member.withdrawn() ? UNKNOWN_MEMBER : member.nickname();
    }

    private static <T, R> PageResponse<R> map(PageResponse<T> page, Function<T, R> mapper) {
        return new PageResponse<>(page.content().stream().map(mapper).toList(), page.page(), page.size(),
                page.totalElements(), page.totalPages(), page.hasNext());
    }

    /** 같은 종류가 여러 번 오면 한 번만 쓴다 */
    private static List<AccuseTargetType> parseTypes(Collection<String> types) {
        if (types == null || types.isEmpty()) {
            throw new BusinessException(AdminErrorCode.ADMIN_INVALID_ACCUSE_TYPE);
        }
        return types.stream().map(AdminAccuseServiceImpl::parseType).distinct().toList();
    }

    private static AccuseTargetType parseType(String type) {
        return AccuseTargetType.fromSlug(type)
                .orElseThrow(() -> new BusinessException(AdminErrorCode.ADMIN_INVALID_ACCUSE_TYPE));
    }

    /** open이면 true, closed면 false */
    private static boolean parseOpen(String status) {
        return switch (status == null ? "" : status.strip().toLowerCase(Locale.ROOT)) {
            case "open" -> true;
            case "closed" -> false;
            default -> throw new BusinessException(AdminErrorCode.ADMIN_INVALID_ACCUSE_STATUS);
        };
    }

    @Override
    public AdminAccusesAutoHideResponse getAutoHideSetting() {
        return accuseService.getAutoHideSetting();
    }

    @Override
    @Transactional
    public AdminAccusesAutoHideResponse changeAutoHideSetting(boolean enabled, int threshold) {
        return accuseService.changeAutoHideSetting(enabled, threshold);
    }

    @Override
    @Transactional
    public void confirmAutoHide(String type, Long targetId) {
        AccuseTargetType targetType = parseType(type);
        // 화면은 숨김일 때만 버튼을 보이지만, 그사이 다른 관리자가 숨김을 풀었을 수 있다. 공개 중인 글을 조치 수에 넣지 않는다
        Key key = new Key(targetType, targetId);
        TargetInfo target = loadTargets(List.of(key)).get(key);
        if (target == null || !"hidden".equals(target.status())) {
            throw new BusinessException(AdminErrorCode.ADMIN_AUTO_HIDE_TARGET_NOT_HIDDEN);
        }
        if (accuseService.confirmAutoHide(targetType.tableName(), targetId) == 0) {
            throw new BusinessException(AdminErrorCode.ADMIN_ACCUSE_NOT_AUTO_HIDDEN);
        }
    }
}
