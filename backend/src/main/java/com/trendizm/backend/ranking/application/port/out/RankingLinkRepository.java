package com.trendizm.backend.ranking.application.port.out;

import com.trendizm.backend.ranking.application.dto.RankingLinkSourceResponse;
import com.trendizm.backend.ranking.application.port.out.external.RankedLink;
import com.trendizm.backend.ranking.domain.entity.TrendRankingLink;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** 구현체는 adapter/out/persistence/JpaRankingLinkRepository (Spring Data가 자동 구현) */
public interface RankingLinkRepository {

    TrendRankingLink save(TrendRankingLink link);

    /** 여러 순위의 링크를 한 번에 가져온다. 한 순위 안에서는 sortOrder 순이다 */
    List<TrendRankingLink> findByRankingIdInOrderBySortOrderAscIdAsc(Collection<Long> rankingIds);

    Optional<TrendRankingLink> findById(Long id);

    /**
     * 링크 전부의 게시물 정보(제목·주소·설명·게시일). 최근에 저장한 링크부터(id 내림차순).
     * 엔티티 대신 필요한 칼럼만 읽는다. 구현은 JpaRankingLinkRepository의 @Query
     */
    List<RankingLinkSourceResponse> findAllSources();

    /** id로 여러 링크를 가져온다. 없는 id는 결과에 빠진다 */
    List<TrendRankingLink> findByIdIn(Collection<Long> ids);

    void delete(TrendRankingLink link);

    /** 같은 순위에 이 주소의 다른 링크가 있으면 true. 링크 하나를 고칠 때 주소가 겹치는지 본다 */
    boolean existsByRankingIdAndUrlAndIdNot(Long rankingId, String url, Long id);

    /**
     * 다른 링크가 이 썸네일 파일명을 쓰고 있으면 true. 썸네일을 저장하기 전에 다른 링크의 파일을 덮어쓰지 않는지 본다.
     * 파일명에는 순위 키워드와 표시 순서가 들어가서, 편집판에서 순위·링크 순서·키워드를 고치면 다른 링크의 이름과 겹칠 수 있다
     */
    boolean existsByThumbnailAndIdNot(String thumbnail, Long id);

    /**
     * 화면에 나오는 링크 전부: 플랫폼·카테고리별 가장 최근 스냅샷의 1~10위(미분류 카테고리 제외)에 달린 링크.
     * 순서는 카테고리 id → 순위 → 링크 sortOrder 순이다. 플랫폼 순서는 정하지 않는다(필요하면 부르는 쪽에서 정렬한다).
     * 순위 조회(RankingServiceImpl.getLatestSnapshot)와 같은 범위다. 한쪽 범위를 바꾸면 다른 쪽도 맞춘다.
     * 구현은 JpaRankingLinkRepository의 @Query (가장 최근 스냅샷을 묶음마다 고르는 조회는 메서드 이름으로 쓸 수 없다)
     */
    List<RankedLink> findRankedLinks();
}
