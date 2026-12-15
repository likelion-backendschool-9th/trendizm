package com.trendizm.backend.lookup.application.port.out;

import com.trendizm.backend.lookup.application.port.out.external.CountByKey;
import com.trendizm.backend.lookup.application.port.out.external.VoteCounts;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import com.trendizm.backend.lookup.domain.enums.MemeInterpretationStatus;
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

    /** 문서의 의견을 상태로 걸러서. 정렬은 pageable로 준다(예: 최신순) */
    Page<MemeInterpretation> findByMemeIdAndStatus(Long memeId, MemeInterpretationStatus status, Pageable pageable);

    /**
     * findByMemeIdOrderByTrust와 같은 순서로 pageable 크기만큼만 목록으로. 전체 개수(count 쿼리)가 필요 없을 때 쓴다.
     * 예: 임베딩 텍스트에 넣을 상위 의견(투표마다 불린다)
     */
    List<MemeInterpretation> findTopByMemeIdOrderByTrust(Long memeId, Pageable pageable);

    /**
     * 관리자 의견 목록. 작성자가 지운 의견은 빼고 관리자가 숨긴 의견은 넣는다.
     * 순서는 findByMemeIdOrderByTrust와 같다(찬성 - 반대, 같으면 최신, 같으면 id). pageable의 정렬은 쓰지 않는다.
     */
    List<MemeInterpretation> findByMemeIdAndDeletedAtIsNullOrderByTrust(Long memeId, Pageable pageable);

    /** 문서의 지우지 않은 의견(관리자가 숨긴 의견 포함). 문서를 함께 지워도 되는지 볼 때 쓴다 */
    List<MemeInterpretation> findByMemeIdAndDeletedAtIsNull(Long memeId);

    /** 변경 감지한 수정을 바로 DB에 반영한다. 응답에 새 updatedAt을 담을 때 쓴다 */
    void flush();

    /** 여러 개를 한 번에(상태 무관). 관리자 신고 목록에서 대상 정보를 붙일 때 쓴다 */
    List<MemeInterpretation> findByIdIn(Collection<Long> ids);

    /** 문서마다 동의가 가장 많은 공개 의견 하나씩(같으면 최신). 공개 의견이 없는 문서는 결과에 없다 */
    List<MemeInterpretation> findMostAgreedByMemeIds(Collection<Long> memeIds);

    /**
     * 관리자가 숨기거나 푼다. 엔티티로 바꾸면 updated_at도 바뀌어 고치지 않은 의견에 "(수정됨)"이 붙으므로 쿼리로 바꾼다.
     * 작성자가 지운 의견과 이미 그 상태인 의견은 바꾸지 않는다. 바뀐 행 수(0 또는 1)를 돌려준다.
     * 신고 잠금을 기다린 뒤 이 결과로 바뀌었는지 판단하므로, 그사이 다른 처리가 먼저 숨겼으면 0이다
     */
    int changeStatus(Long id, MemeInterpretationStatus status);

    /** 문서 id별 공개 의견 수. 공개 의견이 없는 문서는 결과에 없다 */
    List<CountByKey> countPublicGroupByMemeId(Collection<Long> memeIds);

    /** 작성자 id별 의견 수(숨긴 의견 포함). 하나도 없는 회원은 결과에 없다 */
    List<CountByKey> countGroupByUserId(Collection<Long> userIds);

    /**
     * 회원이 쓴 의견(숨긴 의견 포함, 작성자가 지운 의견 제외). 정렬은 pageable로 준다.
     * 개수는 countGroupByUserId와 같은 조건이다
     */
    Page<MemeInterpretation> findByUserIdAndDeletedAtIsNull(Long userId, Pageable pageable);
}
