package com.trendizm.backend.lookup.application.port.out;

import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface MemeInterpretationRepository {

    MemeInterpretation save(MemeInterpretation interpretation);

    Optional<MemeInterpretation> findById(Long id);

    /** 찬성·반대 수를 DB에서 바로 더한다(동시 투표에도 수가 틀어지지 않게). 예: 동의→비동의 변경은 (-1, +1) */
    void addVoteCounts(Long id, int agreeDelta, int disagreeDelta);

    /** 투표 응답용 찬성·반대 수. 엔티티를 거치지 않아 같은 트랜잭션에서 먼저 읽은 값이 아니라 DB 값이 나온다 */
    Optional<VoteCounts> findVoteCountsById(Long id);

    /** 문서의 공개 의견을 신뢰도순(찬성 - 반대 내림차순, 같으면 최신순)으로. 숨긴 의견은 빠진다. pageable의 정렬은 쓰지 않는다 */
    Page<MemeInterpretation> findByMemeIdOrderByTrust(Long memeId, Pageable pageable);

    /** 여러 개를 한 번에(상태 무관). 관리자 신고 목록에서 대상 정보를 붙일 때 쓴다 */
    List<MemeInterpretation> findByIdIn(Collection<Long> ids);
}
