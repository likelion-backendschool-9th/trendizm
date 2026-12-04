package com.trendizm.backend.ranking.application.port.out;

import com.trendizm.backend.ranking.domain.entity.TrendRanking;
import com.trendizm.backend.ranking.domain.enums.Platform;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 구현체는 adapter/out/persistence/JpaRankingRepository (Spring Data가 자동 구현).
 * 메서드 이름을 Spring Data 규칙(findByXxx 등)대로 추가하면 쿼리를 따로 쓰지 않아도 된다.
 */
public interface RankingRepository {

    /** 바로 DB에 반영한다(IDENTITY). 스냅샷 안에서 순위가 겹치면 여기서 DataIntegrityViolationException이 난다 */
    TrendRanking save(TrendRanking ranking);

    Optional<TrendRanking> findById(Long id);

    /** 가장 최근 스냅샷의 순위 하나. 이 순위의 collectedAt으로 그 스냅샷을 찾는다 */
    Optional<TrendRanking> findFirstByPlatformAndCategoryIdOrderByCollectedAtDesc(Platform platform, Long categoryId);

    /**
     * 한 스냅샷에서 순위 번호가 maxRank 이하인 것(TrendRanking.MAX_SHOWN_RANK: 1~10위). 저장은 전부 하고 조회 응답에는 10위까지만 준다.
     * 빈 번호가 있으면 그만큼 적게 준다(예: 1~9위와 11위가 있으면 9개)
     */
    List<TrendRanking> findByPlatformAndCategoryIdAndCollectedAtAndRankLessThanEqualOrderByRankAsc(
            Platform platform, Long categoryId, LocalDateTime collectedAt, int maxRank);

    /** 한 스냅샷의 순위 전부(10위 밖 포함). 관리자 편집판 저장이 10위 밖의 순위 번호를 다시 매길 때 쓴다 */
    List<TrendRanking> findByPlatformAndCategoryIdAndCollectedAtOrderByRankAsc(
            Platform platform, Long categoryId, LocalDateTime collectedAt);

    void delete(TrendRanking ranking);

    /**
     * 쌓아 둔 변경(삭제·수정)을 바로 DB에 보낸다. 순위 링크(RankingLinkRepository)의 변경도 함께 보낸다(같은 영속성 컨텍스트).
     * 편집판 저장에서 순위를 서로 바꿀 때 UNIQUE 검사가 문장마다 이뤄져서 순서대로 보내야 한다(RankingEditServiceImpl.saveBoard)
     */
    void flush();

    /** 그 카테고리에 저장된 순위가 하나라도 있으면 true. 카테고리를 지울 수 있는지 확인한다 */
    boolean existsByCategoryId(Long categoryId);

    /** 같은 스냅샷(플랫폼·카테고리·수집 시각)이 이미 있으면 true. 같은 수집 결과를 다시 올리는지 확인한다 */
    boolean existsByPlatformAndCategoryIdAndCollectedAt(Platform platform, Long categoryId, LocalDateTime collectedAt);
}
