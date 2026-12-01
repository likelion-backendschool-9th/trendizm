package com.trendizm.backend.accuse.application.port.in;

import com.trendizm.backend.accuse.application.dto.AccuseDetailResponse;
import com.trendizm.backend.accuse.application.dto.AccuseResponse;
import com.trendizm.backend.accuse.application.dto.AccuseTargetSummary;
import com.trendizm.backend.accuse.application.dto.AccuseThresholdReachedEvent;
import com.trendizm.backend.accuse.application.dto.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.exception.AccuseErrorCode;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.accuse.application.port.out.AccuseRepository;
import com.trendizm.backend.accuse.application.port.out.OpenAccuseCount;
import com.trendizm.backend.accuse.application.port.out.OpenReasonCount;
import com.trendizm.backend.accuse.domain.entity.Accuse;
import com.trendizm.backend.accuse.domain.enums.AccuseReason;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.global.validation.TextPattern;
import lombok.RequiredArgsConstructor;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccuseServiceImpl implements AccuseService {

    private final AccuseRepository accuseRepository;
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
    public AccuseResponse accuse(CreateAccuseCommand command) {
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
                            reason, description));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(AccuseErrorCode.ACCUSE_ALREADY_EXISTS);
        }
        publishIfThresholdReached(saved);
        return AccuseResponse.from(saved);
    }

    /**
     * 방금 저장한 신고까지 세어 기준 수와 정확히 같을 때만 발행한다(그 뒤 신고로는 다시 발행하지 않는다).
     * 같은 대상에 신고가 거의 동시에 들어오면 서로의 신고가 아직 커밋 전이라 둘 다 기준 수를 볼 수 있다(두 번 발행, 허용).
     * 둘 다 못 보는 경우는 없다. 늦게 센 쪽은 먼저 커밋된 신고까지 본다
     */
    private void publishIfThresholdReached(Accuse saved) {
        long open = accuseRepository.countByTargetAndTargetIdAndClosedAtIsNull(saved.getTarget(), saved.getTargetId());
        if (open == threshold) {
            eventPublisher.publishEvent(new AccuseThresholdReachedEvent(
                    saved.getTarget(), saved.getTargetId(), saved.getTargetUserId(), open));
        }
    }

    /** 변경 감지로 저장한다. 같은 처리에서 닫은 신고는 모두 같은 처리 시각을 갖는다 */
    @Override
    @Transactional
    public int closeOpenAccuses(String target, Long targetId) {
        List<Accuse> open = accuseRepository.findByTargetAndTargetIdAndClosedAtIsNull(target, targetId);
        LocalDateTime now = LocalDateTime.now();
        open.forEach(accuse -> accuse.close(now));
        return open.size();
    }

    @Override
    public Set<Long> getAccusedTargetIds(String target, Collection<Long> targetIds, Long userId) {
        if (userId == null || targetIds.isEmpty()) {
            return Set.of();
        }
        return accuseRepository.findByTargetAndUserIdAndTargetIdIn(target, userId, targetIds).stream()
                .map(Accuse::getTargetId)
                .collect(Collectors.toUnmodifiableSet());
    }

    /** 대상 묶음을 먼저 페이지로 가져오고, 그 대상들의 사유별 건수를 한 번에 센다(쿼리 2번) */
    @Override
    public PageResponse<AccuseTargetSummary> getOpenAccuseSummaries(String target, int page, int size) {
        Page<OpenAccuseCount> counts = accuseRepository.findOpenAccuseCounts(target, PageRequest.of(page, size));
        List<Long> targetIds = counts.getContent().stream().map(OpenAccuseCount::targetId).toList();
        Map<Long, Map<AccuseReason, Long>> reasonsByTarget = new HashMap<>();
        if (!targetIds.isEmpty()) {
            for (OpenReasonCount row : accuseRepository.findOpenReasonCounts(target, targetIds)) {
                reasonsByTarget.computeIfAbsent(row.targetId(), id -> new EnumMap<>(AccuseReason.class))
                        .put(row.reason(), row.count());
            }
        }
        return PageResponse.from(counts, count -> new AccuseTargetSummary(
                count.targetId(),
                count.count(),
                toSlugMap(reasonsByTarget.getOrDefault(count.targetId(), Map.of())),
                count.lastAccusedAt()));
    }

    @Override
    public List<AccuseDetailResponse> getOpenAccuses(String target, Long targetId) {
        return accuseRepository.findByTargetAndTargetIdAndClosedAtIsNull(target, targetId).stream()
                .sorted(Comparator.comparing(Accuse::getId))
                .map(AccuseDetailResponse::from)
                .toList();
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
