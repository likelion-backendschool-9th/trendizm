package com.trendizm.backend.ranking.adapter.out.persistence;

import com.trendizm.backend.ranking.application.dto.RankingLinkSourceResponse;
import com.trendizm.backend.ranking.application.port.out.external.RankedLink;
import com.trendizm.backend.ranking.application.port.out.RankingLinkRepository;
import com.trendizm.backend.ranking.domain.entity.TrendRanking;
import com.trendizm.backend.ranking.domain.entity.TrendRankingCategory;
import com.trendizm.backend.ranking.domain.entity.TrendRankingLink;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** RankingLinkRepository(out 포트)의 메서드를 Spring Data가 구현한다. 서비스는 RankingLinkRepository만 안다. */
public interface JpaRankingLinkRepository extends JpaRepository<TrendRankingLink, Long>, RankingLinkRepository {

    @Override
    @Query("""
            select new com.trendizm.backend.ranking.application.dto.RankingLinkSourceResponse(
                l.title, l.url, l.description, l.publishedAt)
            from TrendRankingLink l
            order by l.id desc
            """)
    List<RankingLinkSourceResponse> findAllSources();

    @Override
    default List<RankedLink> findRankedLinks() {
        return findRankedLinksExcept(TrendRankingCategory.UNCATEGORIZED_SLUG, TrendRanking.MAX_SHOWN_RANK);
    }

    /**
     * 순위 조회(getLatestSnapshot)의 두 단계를 한 쿼리로 쓴다. excludedSlug 카테고리(미분류)는 뺀다.
     * - 가장 최근 스냅샷: 같은 플랫폼·카테고리에서 collectedAt이 가장 큰 순위들
     * - 1~10위: 순위 번호가 maxRank(TrendRanking.MAX_SHOWN_RANK) 이하. 조회와 같이 앞에서 10개가 아니라 번호로 본다
     * 순서: 카테고리 id → 순위 → 링크 sortOrder. platform은 문자열로 저장돼 정렬하면 알파벳 순이 되므로 서비스가 정렬한다.
     */
    @Query("""
            select new com.trendizm.backend.ranking.application.port.out.external.RankedLink(
                l.id, r.platform, c.slug, r.keyword, r.collectedAt, l.sortOrder, l.url, l.thumbnail)
            from TrendRankingLink l
            join TrendRanking r on r.id = l.rankingId
            join TrendRankingCategory c on c.id = r.categoryId
            where c.slug <> :excludedSlug
              and r.collectedAt = (select max(r2.collectedAt) from TrendRanking r2
                                   where r2.platform = r.platform and r2.categoryId = r.categoryId)
              and r.rank <= :maxRank
            order by r.categoryId, r.rank, l.sortOrder, l.id
            """)
    List<RankedLink> findRankedLinksExcept(@Param("excludedSlug") String excludedSlug, @Param("maxRank") int maxRank);
}
