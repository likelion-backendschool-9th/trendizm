package com.trendizm.backend.accuse.application.port.in;

import com.trendizm.backend.accuse.application.dto.AccuseResponse;
import com.trendizm.backend.accuse.application.dto.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.exception.AccuseErrorCode;
import com.trendizm.backend.accuse.application.port.AccuseService;
import com.trendizm.backend.accuse.application.port.out.AccuseRepository;
import com.trendizm.backend.accuse.domain.entity.Accuse;
import com.trendizm.backend.accuse.domain.enums.AccuseReason;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.validation.TextPattern;
import lombok.RequiredArgsConstructor;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccuseServiceImpl implements AccuseService {

    private final AccuseRepository accuseRepository;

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
        try {
            Accuse saved = accuseRepository.saveAndFlush(
                    Accuse.create(command.target(), command.targetId(), command.targetUserId(), command.userId(),
                            reason, description));
            return AccuseResponse.from(saved);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(AccuseErrorCode.ACCUSE_ALREADY_EXISTS);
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
}
