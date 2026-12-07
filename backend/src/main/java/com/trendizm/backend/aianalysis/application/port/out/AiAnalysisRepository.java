package com.trendizm.backend.aianalysis.application.port.out;

import com.trendizm.backend.aianalysis.domain.entity.AiAnalysis;
import com.trendizm.backend.aianalysis.domain.enums.AiAnalysisStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;

/** AI 검토 결과 저장소(out 포트). 구현체는 adapter/out/persistence/JpaAiAnalysisRepository */
public interface AiAnalysisRepository {

    AiAnalysis save(AiAnalysis analysis);

    void delete(AiAnalysis analysis);

    Optional<AiAnalysis> findByTargetAndTargetId(String target, Long targetId);

    List<AiAnalysis> findByTargetAndTargetIdIn(String target, Collection<Long> targetIds);

    /** AI가 표시했고 관리자가 아직 확인하지 않은 결과("AI 확인 필요"). 하루 검토 수가 적어 많지 않다 */
    List<AiAnalysis> findByTargetAndFlaggedTrueAndCheckedAtIsNull(String target);

    long countByTargetAndFlaggedTrueAndCheckedAtIsNull(String target);

    /** 다시 검토할 결과(대기·실패)를 오래된 순으로 */
    List<AiAnalysis> findByStatusInOrderByUpdatedAtAscIdAsc(Collection<AiAnalysisStatus> statuses, Pageable pageable);
}
