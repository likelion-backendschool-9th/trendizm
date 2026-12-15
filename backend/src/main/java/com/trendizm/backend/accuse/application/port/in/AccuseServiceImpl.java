package com.trendizm.backend.accuse.application.port.in;

import com.trendizm.backend.accuse.application.dto.AccuseDetailResponse;
import com.trendizm.backend.accuse.application.dto.ItemAccusesResponse;
import com.trendizm.backend.accuse.application.dto.ItemsCommentAccusesResponse;
import com.trendizm.backend.accuse.application.dto.ItemsRecommendationAccusesResponse;
import com.trendizm.backend.accuse.application.dto.LookupCommentAccusesResponse;
import com.trendizm.backend.accuse.application.dto.LookupInterpretationAccusesResponse;
import com.trendizm.backend.accuse.application.dto.LookupMemeAccusesResponse;
import com.trendizm.backend.accuse.application.dto.RatingsReviewAccusesResponse;
import com.trendizm.backend.accuse.application.dto.AccuseTargetSummaryResponse;
import com.trendizm.backend.accuse.application.event.AccuseAutoHideReachedEvent;
import com.trendizm.backend.accuse.application.dto.AdminAccusesAutoHideResponse;
import com.trendizm.backend.accuse.application.event.AccuseThresholdReachedEvent;
import com.trendizm.backend.accuse.application.dto.ClosedAccuseSummaryResponse;
import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.dto.ReceivedAccuseResponse;
import com.trendizm.backend.accuse.application.dto.ReceivedAccuseStatsResponse;
import com.trendizm.backend.accuse.application.exception.AccuseErrorCode;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.accuse.application.port.out.external.AccuseReasonCount;
import com.trendizm.backend.accuse.application.port.out.AccuseRepository;
import com.trendizm.backend.accuse.application.port.out.AccuseSettingRepository;
import com.trendizm.backend.accuse.application.port.out.external.ClosedAccuseAction;
import com.trendizm.backend.accuse.application.port.out.external.ClosedAccuseTarget;
import com.trendizm.backend.accuse.application.port.out.external.OpenAccuseCount;
import com.trendizm.backend.accuse.application.port.out.external.TargetAccuseCount;
import com.trendizm.backend.accuse.domain.entity.Accuse;
import com.trendizm.backend.accuse.domain.entity.AccuseSetting;
import com.trendizm.backend.accuse.domain.enums.AccuseCloseAction;
import com.trendizm.backend.accuse.domain.enums.AccuseReason;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.global.validation.TextPattern;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccuseServiceImpl implements AccuseService {

    /** 받은 신고 중 관리자가 글에 조치하며 닫은 처리. 어느 처리를 넣을지는 enum의 actioned가 정한다 */
    private static final List<AccuseCloseAction> ACTIONED = Arrays.stream(AccuseCloseAction.values())
            .filter(AccuseCloseAction::isActioned).toList();

    private final AccuseRepository accuseRepository;
    private final AccuseSettingRepository settingRepository;
    private final ApplicationEventPublisher eventPublisher;

    /** 처리 대기 신고가 이 수에 처음 닿으면 AccuseThresholdReachedEvent를 발행한다. 모든 대상이 같은 값을 쓴다 */
    @Value("${trendizm.accuse.threshold:3}")
    private long threshold;

    /**
     * 내용 검사(제어 문자, 보이는 글자 없음)는 요청 DTO에서도 하지만, 어느 도메인에서 불러도 같은 결과가 나오도록 여기서 다시 한다.
     * 이미 신고했는지 먼저 확인해 대부분은 여기서 409로 끝낸다.
     * 확인과 저장 사이에 같은 사람이 한 번 더 보내면 DB의 (target, target_id, user_id) UNIQUE에서 막히고, 그것도 409로 바꾼다
     */
    @Override
    @Transactional
    public LookupMemeAccusesResponse accuseLookupMeme(CreateAccuseCommand command) {
        return LookupMemeAccusesResponse.from(save(command));
    }

    @Override
    @Transactional
    public LookupInterpretationAccusesResponse accuseLookupInterpretation(CreateAccuseCommand command) {
        return LookupInterpretationAccusesResponse.from(save(command));
    }

    @Override
    @Transactional
    public LookupCommentAccusesResponse accuseLookupComment(CreateAccuseCommand command) {
        return LookupCommentAccusesResponse.from(save(command));
    }

    @Override
    @Transactional
    public RatingsReviewAccusesResponse accuseRatingsReview(CreateAccuseCommand command) {
        return RatingsReviewAccusesResponse.from(save(command));
    }

    @Override
    @Transactional
    public ItemAccusesResponse accuseItem(CreateAccuseCommand command) {
        return ItemAccusesResponse.from(save(command));
    }

    @Override
    @Transactional
    public ItemsRecommendationAccusesResponse accuseItemsRecommendation(CreateAccuseCommand command) {
        return ItemsRecommendationAccusesResponse.from(save(command));
    }

    @Override
    @Transactional
    public ItemsCommentAccusesResponse accuseItemsComment(CreateAccuseCommand command) {
        return ItemsCommentAccusesResponse.from(save(command));
    }

    private Accuse save(CreateAccuseCommand command) {
        if (command.userId() != null && command.userId().equals(command.targetUserId())) {
            throw new BusinessException(AccuseErrorCode.ACCUSE_OWN_TARGET);
        }
        AccuseReason reason = AccuseReason.fromSlug(command.reason())
                .orElseThrow(() -> new BusinessException(AccuseErrorCode.ACCUSE_INVALID_REASON));
        if (command.description() != null && !command.description().matches(TextPattern.NO_CONTROL)) {
            throw new BusinessException(AccuseErrorCode.ACCUSE_DESCRIPTION_INVALID);
        }
        String description = Accuse.normalizeDescription(command.description());
        if (reason.requiresDescription() && description == null) {
            throw new BusinessException(AccuseErrorCode.ACCUSE_DESCRIPTION_REQUIRED);
        }
        if (description != null && description.length() > Accuse.MAX_DESCRIPTION_LENGTH) {
            throw new BusinessException(AccuseErrorCode.ACCUSE_DESCRIPTION_TOO_LONG);
        }
        if (accuseRepository.existsByTargetAndTargetIdAndUserId(command.target(), command.targetId(), command.userId())) {
            throw new BusinessException(AccuseErrorCode.ACCUSE_ALREADY_EXISTS);
        }
        // catch는 저장의 UNIQUE 위반만 잡는다. 이벤트를 받는 쪽에서 난 DB 오류까지 "이미 신고함"(409)으로 바꾸지 않게 발행은 밖에서 한다
        Accuse saved;
        try {
            saved = accuseRepository.saveAndFlush(
                    Accuse.create(command.target(), command.targetId(), command.targetUserId(), command.userId(),
                            reason, description, command.targetContent()));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(AccuseErrorCode.ACCUSE_ALREADY_EXISTS);
        }
        publishIfThresholdReached(saved);
        return saved;
    }

    /**
     * 방금 저장한 신고까지 센다. 센 수는 커밋된 신고와 이 신고뿐이라, 같은 대상에 신고가 거의 동시에 들어오면
     * 서로의 신고를 못 보고 둘 다 기준보다 적게 셀 수 있다.
     * - 관리자 알림: 기준 수와 정확히 같을 때만 발행한다(신고마다 알림이 가지 않게). 동시 신고로 건너뛰면 그 대상의 알림은 가지 않는다(허용)
     * - 자동 숨김: 기준 수 이상이면 발행한다. 동시 신고로 건너뛰었거나, 켜기 전·기준을 낮추기 전에 이미 넘었거나, 숨기다 실패했어도
     *   다음 신고 때 다시 발행된다. 숨기면 대기 신고가 모두 닫혀 다시 0부터 세므로 같은 대상에 계속 발행되지 않는다
     */
    private void publishIfThresholdReached(Accuse saved) {
        long open = accuseRepository.countByTargetAndTargetIdAndClosedAtIsNull(saved.getTarget(), saved.getTargetId());
        if (open == threshold) {
            eventPublisher.publishEvent(new AccuseThresholdReachedEvent(
                    saved.getTarget(), saved.getTargetId(), saved.getTargetUserId(), open));
        }
        // 신고 누적 자동 숨김(#210): 켜져 있고 자동 숨김 기준 수 이상일 때. 관리자 알림 기준(3)과 따로 센다
        AccuseSetting setting = currentSetting();
        if (setting.isAutoHideEnabled() && open >= setting.getAutoHideThreshold()) {
            eventPublisher.publishEvent(new AccuseAutoHideReachedEvent(saved.getTarget(), saved.getTargetId(), open));
        }
    }

    @Override
    public AdminAccusesAutoHideResponse getAutoHideSetting() {
        return AdminAccusesAutoHideResponse.from(currentSetting());
    }

    /** 행이 없으면 만들고, 있으면 변경 감지로 저장한다 */
    @Override
    @Transactional
    public AdminAccusesAutoHideResponse changeAutoHideSetting(boolean enabled, int threshold) {
        if (threshold < AccuseSetting.MIN_AUTO_HIDE_THRESHOLD || threshold > AccuseSetting.MAX_AUTO_HIDE_THRESHOLD) {
            throw new BusinessException(AccuseErrorCode.ACCUSE_INVALID_AUTO_HIDE_THRESHOLD);
        }
        LocalDateTime now = LocalDateTime.now();
        AccuseSetting setting = settingRepository.findById(AccuseSetting.SINGLE_ID)
                .map(found -> {
                    found.changeAutoHide(enabled, threshold, now);
                    return found;
                })
                .orElseGet(() -> settingRepository.save(AccuseSetting.create(enabled, threshold, now)));
        return AdminAccusesAutoHideResponse.from(setting);
    }

    /** 변경 감지로 저장한다. 자동 숨김으로 닫힌 신고만 처리 값이 바뀐다 */
    @Override
    @Transactional
    public int confirmAutoHide(String target, Long targetId) {
        // 가장 최근에 닫힌 묶음이 자동 숨김일 때만 그 묶음을 바꾼다. 한 번의 처리는 같은 처리 시각으로 닫힌다(closeOpenAccuses).
        // - 앞선 자동 숨김을 관리자가 문제없다고 보고 숨김을 풀었다면, 그 신고까지 위반 확정으로 남기지 않는다
        // - 이미 확정했으면 가장 최근 묶음이 숨김이라 0이다(두 관리자가 겹쳐 눌러도 앞선 묶음을 확정하지 않는다)
        List<Accuse> closed = accuseRepository.findByTargetAndTargetIdAndClosedAtIsNotNull(target, targetId);
        List<Accuse> latest = closed.stream()
                .map(Accuse::getClosedAt)
                .max(Comparator.naturalOrder())
                .map(last -> closed.stream().filter(accuse -> last.equals(accuse.getClosedAt())).toList())
                .orElse(List.of());
        List<Accuse> autoHidden = latest.stream()
                .filter(accuse -> accuse.getCloseAction() == AccuseCloseAction.AUTO_HIDDEN)
                .toList();
        autoHidden.forEach(Accuse::confirmAutoHide);
        return autoHidden.size();
    }

    private AccuseSetting currentSetting() {
        return settingRepository.findById(AccuseSetting.SINGLE_ID).orElseGet(AccuseSetting::defaults);
    }

    /** 변경 감지로 저장한다. 같은 처리에서 닫은 신고는 모두 같은 처리 시각과 처리를 갖는다 */
    @Override
    @Transactional
    public int closeOpenAccuses(String target, Long targetId, String action) {
        AccuseCloseAction closeAction = AccuseCloseAction.fromSlug(action)
                .orElseThrow(() -> new IllegalArgumentException("신고 처리 값이 잘못됐습니다: " + action));
        // 잠가서 읽는다. 다른 처리(관리자 숨김, 신고 누적 자동 숨김 등)가 먼저 닫았으면 기다린 뒤 빠져 0건이 된다(#218)
        List<Accuse> open = accuseRepository.findOpenForUpdate(target, targetId);
        LocalDateTime now = LocalDateTime.now();
        open.forEach(accuse -> accuse.close(now, closeAction));
        return open.size();
    }

    @Override
    public Map<Long, Long> countOpenAccuses(String target, Collection<Long> targetIds) {
        if (targetIds.isEmpty()) {
            return Map.of();
        }
        return accuseRepository.countOpenGroupByTargetId(target, targetIds).stream()
                .collect(Collectors.toMap(TargetAccuseCount::targetId, TargetAccuseCount::count));
    }

    @Override
    public PageResponse<ReceivedAccuseResponse> getReceivedAccuses(Long memberId, int page, int size) {
        return PageResponse.from(accuseRepository.findByTargetUserId(memberId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"))), ReceivedAccuseResponse::from);
    }

    @Override
    public ReceivedAccuseStatsResponse getReceivedAccuseStats(Long memberId) {
        return new ReceivedAccuseStatsResponse(
                accuseRepository.countByTargetUserIdAndClosedAtIsNull(memberId),
                countClosedTargets(memberId, ACTIONED),
                countClosedTargets(memberId, List.of(AccuseCloseAction.AD_MARKED)));
    }

    /** 글 하나를 숨기면 그 글의 처리 대기 신고가 모두 닫히므로, 신고 건수가 아니라 글 수로 센다 */
    private long countClosedTargets(Long memberId, List<AccuseCloseAction> closeActions) {
        return accuseRepository.countClosedTargetsOfUserGroupByTarget(memberId, closeActions).stream()
                .mapToLong(Long::longValue).sum();
    }

    @Override
    public Map<Long, Long> countAllOpenAccuses(String target) {
        return accuseRepository.countOpenGroupByTargetIdOf(target).stream()
                .collect(Collectors.toMap(TargetAccuseCount::targetId, TargetAccuseCount::count));
    }

    @Override
    public long countOpenTargets(String target) {
        return sum(accuseRepository.countOpenTargetsGroupByTarget(List.of(target)));
    }

    @Override
    public boolean hasAccuses(String target, Collection<Long> targetIds) {
        return !targetIds.isEmpty() && accuseRepository.existsByTargetAndTargetIdIn(target, targetIds);
    }

    @Override
    public Set<Long> getAccusedTargetIds(String target, Collection<Long> targetIds, Long userId) {
        if (userId == null || targetIds.isEmpty()) {
            return Set.of();
        }
        return Set.copyOf(accuseRepository.findAccusedTargetIds(target, targetIds, userId));
    }

    /** 대상 묶음을 먼저 페이지로 가져오고, 그 대상들의 사유별 건수를 한 번에 센다(쿼리 3번: 묶음, 전체 수, 사유) */
    @Override
    public PageResponse<AccuseTargetSummaryResponse> getOpenAccuseSummaries(Collection<String> targets, int page, int size) {
        if (targets.isEmpty()) {
            return toPage(List.of(), page, size, 0);
        }
        List<OpenAccuseCount> counts = accuseRepository.findOpenAccuseCounts(targets, PageRequest.of(page, size));
        long total = sum(accuseRepository.countOpenTargetsGroupByTarget(targets));
        List<Long> targetIds = counts.stream().map(OpenAccuseCount::targetId).distinct().toList();
        Map<TargetKey, Map<AccuseReason, Long>> reasonsByTarget = targetIds.isEmpty()
                ? Map.of()
                : groupReasons(accuseRepository.findOpenReasonCounts(targets, targetIds));
        List<AccuseTargetSummaryResponse> content = counts.stream()
                .map(count -> new AccuseTargetSummaryResponse(
                        count.target(),
                        count.targetId(),
                        count.count(),
                        toSlugMap(reasonsByTarget.getOrDefault(new TargetKey(count.target(), count.targetId()), Map.of())),
                        count.firstAccusedAt(),
                        count.lastAccusedAt()))
                .toList();
        return toPage(content, page, size, total);
    }

    /** 대상 묶음을 먼저 페이지로 가져오고, 그 대상들의 사유별 건수와 마지막 처리를 구한다(쿼리 4번). 신고 내용은 읽지 않는다 */
    @Override
    public PageResponse<ClosedAccuseSummaryResponse> getClosedAccuseSummaries(Collection<String> targets, LocalDateTime since,
                                                                              int page, int size) {
        if (targets.isEmpty()) {
            return toPage(List.of(), page, size, 0);
        }
        List<ClosedAccuseTarget> closed = accuseRepository.findClosedAccuseTargets(
                targets, since, PageRequest.of(page, size));
        long total = sum(accuseRepository.countClosedTargetsGroupByTarget(targets, since));
        if (closed.isEmpty()) {
            return toPage(List.of(), page, size, total);
        }
        List<Long> targetIds = closed.stream().map(ClosedAccuseTarget::targetId).distinct().toList();
        Map<TargetKey, Map<AccuseReason, Long>> reasonsByTarget =
                groupReasons(accuseRepository.findClosedReasonCounts(targets, targetIds));
        Map<TargetKey, ClosedAccuseAction> lastActions = accuseRepository.findClosedActions(targets, targetIds).stream()
                .collect(Collectors.toMap(row -> new TargetKey(row.target(), row.targetId()), Function.identity(),
                        BinaryOperator.maxBy(Comparator.comparing(ClosedAccuseAction::closedAt))));
        List<ClosedAccuseSummaryResponse> content = closed.stream()
                .map(row -> {
                    TargetKey key = new TargetKey(row.target(), row.targetId());
                    return toClosedSummary(row, reasonsByTarget.getOrDefault(key, Map.of()), lastActions.get(key));
                })
                .toList();
        return toPage(content, page, size, total);
    }

    @Override
    public List<AccuseDetailResponse> getOpenAccuses(String target, Long targetId) {
        return toDetails(accuseRepository.findByTargetAndTargetIdAndClosedAtIsNull(target, targetId));
    }

    @Override
    public List<AccuseDetailResponse> getClosedAccuses(String target, Long targetId) {
        return toDetails(accuseRepository.findByTargetAndTargetIdAndClosedAtIsNotNull(target, targetId));
    }

    /** 목록의 한 대상. 테이블이 다르면 id가 같아도 다른 대상이다 */
    private record TargetKey(String target, Long targetId) {
    }

    private static List<AccuseDetailResponse> toDetails(List<Accuse> accuses) {
        return accuses.stream()
                .sorted(Comparator.comparing(Accuse::getId))
                .map(AccuseDetailResponse::from)
                .toList();
    }

    private static Map<TargetKey, Map<AccuseReason, Long>> groupReasons(List<AccuseReasonCount> rows) {
        Map<TargetKey, Map<AccuseReason, Long>> result = new HashMap<>();
        for (AccuseReasonCount row : rows) {
            result.computeIfAbsent(new TargetKey(row.target(), row.targetId()), key -> new EnumMap<>(AccuseReason.class))
                    .put(row.reason(), row.count());
        }
        return result;
    }

    private static ClosedAccuseSummaryResponse toClosedSummary(ClosedAccuseTarget closed, Map<AccuseReason, Long> reasons,
                                                               ClosedAccuseAction lastAction) {
        return new ClosedAccuseSummaryResponse(
                closed.target(),
                closed.targetId(),
                sum(reasons.values()),
                toSlugMap(reasons),
                lastAction == null || lastAction.closeAction() == null ? null : lastAction.closeAction().slug(),
                closed.lastClosedAt());
    }

    private static long sum(Collection<Long> counts) {
        return counts.stream().mapToLong(Long::longValue).sum();
    }

    private static <T> PageResponse<T> toPage(List<T> content, int page, int size, long total) {
        int totalPages = (int) ((total + size - 1) / size);
        return new PageResponse<>(content, page, size, total, totalPages, page + 1 < totalPages);
    }

    /** 사유 enum 순서를 지키며 slug로 바꾼다 */
    private static Map<String, Long> toSlugMap(Map<AccuseReason, Long> counts) {
        Map<String, Long> result = new LinkedHashMap<>();
        for (AccuseReason reason : AccuseReason.values()) {
            Long count = counts.get(reason);
            if (count != null) {
                result.put(reason.slug(), count);
            }
        }
        return result;
    }
}
