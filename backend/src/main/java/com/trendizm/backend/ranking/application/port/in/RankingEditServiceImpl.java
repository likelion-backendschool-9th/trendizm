package com.trendizm.backend.ranking.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.ranking.application.dto.AdminRankingsLinkResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsNewResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsResponse;
import com.trendizm.backend.ranking.application.dto.command.RankingDraft;
import com.trendizm.backend.ranking.application.dto.command.RankingLinkDraft;
import com.trendizm.backend.ranking.application.exception.RankingErrorCode;
import com.trendizm.backend.ranking.application.port.RankingEditService;
import com.trendizm.backend.ranking.application.port.RankingService;
import com.trendizm.backend.ranking.application.port.in.lib.UniqueViolations;
import com.trendizm.backend.ranking.application.port.out.RankingLinkRepository;
import com.trendizm.backend.ranking.application.port.out.RankingRepository;
import com.trendizm.backend.ranking.application.port.out.RankingTabRepository;
import com.trendizm.backend.ranking.domain.entity.TrendRanking;
import com.trendizm.backend.ranking.domain.entity.TrendRankingCategory;
import com.trendizm.backend.ranking.domain.entity.TrendRankingLink;
import com.trendizm.backend.ranking.domain.enums.Platform;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자 순위 편집판의 저장. 편집판은 가장 최근 스냅샷의 1~10위(조회 API와 같은 범위)를 보여 주고 고친다.
 * 한 스냅샷에는 10위 밖의 순위도 저장돼 있다(CSV 업로드는 전부 저장한다). 편집판 저장은 이 순위를 지우지 않고 11위부터 번호만 다시 매긴다.
 * 1~10위에 맨 아래쪽을 비워 두고 저장하면 그 순위는 빈 채로 남는다(10위 밖이 올라와 채우지 않는다).
 * 편집판이 10위 밖의 순위를 끌어다 1~10위에 넣으면 그 순위는 id로 온다(10위 밖이어도 받는다).
 * 저장한 뒤의 응답은 관리자 조회(RankingService.getAdminSnapshot)로 만든다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RankingEditServiceImpl implements RankingEditService {

    /** 편집판의 순위 수(1~10위). 조회(TrendRanking.MAX_SHOWN_RANK)와 요청 DTO(SaveRankingBoardRequest.MAX_RANKINGS)와 같다 */
    static final int SHOWN_RANKINGS = TrendRanking.MAX_SHOWN_RANK;

    private final RankingRepository rankingRepository;
    private final RankingTabRepository tabRepository;
    private final RankingLinkRepository linkRepository;
    private final RankingService rankingService;
    private final Clock clock;

    /**
     * 순서:
     * 1. 모든 값을 검사한다(같은 키워드·주소·id, 스냅샷이 그대로인지). 통과해야 바꾸기 시작한다.
     * 2. 1~10위 중 목록에서 뺀 순위(링크 포함)와 고친 순위에서 뺀 링크를 지운다.
     * 3. 순위를 바꾼다. UNIQUE(platform, category_id, collected_at, rank)가 문장마다 검사돼서, 순위가 바뀌는 것은 잠시 음수로 바꿔
     *    보내고(flush) 그다음 원래 순위로 바꾼다(카테고리 적용과 같은 방법). Hibernate는 한 번에 보낼 때 삭제를 수정 뒤에 보내므로
     *    지우기도 먼저 따로 보낸다.
     * 4. 새 순위와 링크를 만들고, 남은 링크의 제목·주소·순서를 바꾼다.
     * 거의 동시에 다른 관리자가 저장해 UNIQUE에 걸리거나 지울 행이 이미 없으면 RANKING_SNAPSHOT_CHANGED로 알린다.
     */
    @Override
    @Transactional
    public AdminRankingsResponse saveBoard(String platformSlug, String categorySlug, LocalDateTime collectedAt,
                                           List<RankingDraft> drafts) {
        TrendRankingCategory category = editableCategory(platformSlug, categorySlug);
        Platform platform = category.getPlatform();
        TrendRanking latest = rankingRepository
                .findFirstByPlatformAndCategoryIdOrderByCollectedAtDesc(platform, category.getId())
                .orElseThrow(() -> new BusinessException(RankingErrorCode.RANKING_SNAPSHOT_NOT_FOUND));
        LocalDateTime snapshotAt = latest.getCollectedAt();
        LocalDateTime startedAt = latest.getStartedAt();
        if (!snapshotAt.equals(collectedAt.truncatedTo(ChronoUnit.MICROS))) {
            throw new BusinessException(RankingErrorCode.RANKING_SNAPSHOT_CHANGED,
                    "그사이 새 수집분(" + snapshotAt + ")이 올라왔습니다. 다시 불러온 뒤 고쳐 주세요.");
        }

        List<TrendRanking> snapshot = rankingRepository.findByPlatformAndCategoryIdAndCollectedAtOrderByRankAsc(
                platform, category.getId(), snapshotAt);
        // 1~10위는 순위 번호로 나눈다. 앞의 저장에서 10위를 비워 두었으면(1~9위, 11위) 11위는 10위 밖이다
        List<TrendRanking> shown = snapshot.stream().filter(ranking -> ranking.getRank() <= SHOWN_RANKINGS).toList();
        List<TrendRanking> hidden = new ArrayList<>(snapshot.stream()
                .filter(ranking -> ranking.getRank() > SHOWN_RANKINGS).toList());
        Map<Long, TrendRanking> snapshotById = snapshot.stream()
                .collect(Collectors.toMap(TrendRanking::getId, Function.identity()));

        List<RankingDraft> rankings = clean(drafts);
        validate(rankings);
        // id로 보낸 10위 밖 순위(편집판이 1~10위에서 뺀 자리를 채우려고 끌어 올린 것)는 10위 밖 목록에서 먼저 뺀다.
        // 그래야 남은 10위 밖 순위와 키워드를 견줄 때 자기 자신과 겹친다고 보지 않는다
        Set<Long> draftIds = rankings.stream().map(RankingDraft::id).filter(Objects::nonNull).collect(Collectors.toSet());
        hidden.removeIf(ranking -> draftIds.contains(ranking.getId()));
        // 링크를 견주고 고칠 순위: 1~10위와 끌어 올린 순위
        Set<Long> editedIds = shown.stream().map(TrendRanking::getId).collect(Collectors.toCollection(HashSet::new));
        draftIds.stream().filter(snapshotById::containsKey).forEach(editedIds::add);
        Map<Long, List<TrendRankingLink>> linksByRanking = linksOf(editedIds);
        Map<String, TrendRanking> hiddenByKeyword = new HashMap<>();
        hidden.forEach(ranking -> hiddenByKeyword.putIfAbsent(keyOf(ranking.getKeyword()), ranking));
        // 순위마다 저장할 대상: 고칠 순위(1~10위), 끌어 올릴 순위(10위 밖의 같은 키워드), 새로 만들 순위(null)
        List<TrendRanking> targets = new ArrayList<>();
        Set<TrendRanking> promoted = Collections.newSetFromMap(new IdentityHashMap<>());
        for (int index = 0; index < rankings.size(); index++) {
            RankingDraft draft = rankings.get(index);
            if (draft.id() == null) {
                // 새 순위의 링크는 모두 새 링크다. 다른 순위의 링크 id를 넣었으면 화면이 예전 상태다
                if (draft.links().stream().anyMatch(link -> link.id() != null)) {
                    throw new BusinessException(RankingErrorCode.RANKING_SNAPSHOT_CHANGED);
                }
                TrendRanking found = hiddenByKeyword.remove(keyOf(draft.keyword()));
                if (found != null) {
                    promoted.add(found);
                    hidden.remove(found);
                }
                targets.add(found);
                continue;
            }
            TrendRanking ranking = snapshotById.get(draft.id());
            if (ranking == null) {
                throw new BusinessException(RankingErrorCode.RANKING_SNAPSHOT_CHANGED);
            }
            Set<Long> ownLinkIds = linksByRanking.getOrDefault(ranking.getId(), List.of()).stream()
                    .map(TrendRankingLink::getId).collect(Collectors.toSet());
            if (draft.links().stream().map(RankingLinkDraft::id).filter(Objects::nonNull)
                    .anyMatch(linkId -> !ownLinkIds.contains(linkId))) {
                throw new BusinessException(RankingErrorCode.RANKING_SNAPSHOT_CHANGED);
            }
            TrendRanking sameHidden = hiddenByKeyword.get(keyOf(draft.keyword()));
            if (sameHidden != null) {
                throw new BusinessException(RankingErrorCode.RANKING_KEYWORD_DUPLICATE,
                        (index + 1) + "위의 키워드가 10위 밖의 " + sameHidden.getRank() + "위와 같습니다: " + draft.keyword()
                                + ". 그 순위를 올리려면 빈 줄에 키워드를 넣어 주세요.");
            }
            targets.add(ranking);
        }
        if (rankings.isEmpty()) {
            // 10위 밖이 없으면 스냅샷이 없어져 그 전 수집분이 가장 최근 것으로 보이고,
            // 있어도 빈 1~10위는 채우지 않으므로 화면에 순위가 하나도 나오지 않는다
            throw new BusinessException(RankingErrorCode.RANKING_LIST_INVALID, "1~10위를 모두 비울 수는 없습니다. 하나 이상 남겨 주세요.");
        }

        try {
            for (TrendRanking ranking : shown) {
                if (!draftIds.contains(ranking.getId())) {
                    linksByRanking.getOrDefault(ranking.getId(), List.of()).forEach(linkRepository::delete);
                    rankingRepository.delete(ranking);
                }
            }
            for (RankingDraft draft : rankings) {
                if (draft.id() == null) {
                    continue;
                }
                Set<Long> keptLinkIds = draft.links().stream().map(RankingLinkDraft::id).filter(Objects::nonNull)
                        .collect(Collectors.toSet());
                linksByRanking.getOrDefault(draft.id(), List.of()).stream()
                        .filter(link -> !keptLinkIds.contains(link.getId()))
                        .forEach(linkRepository::delete);
            }
            rankingRepository.flush();

            // 최종 순위: 목록 순서(1위부터), 남은 10위 밖 순위는 11위부터 원래 순서대로.
            // 목록이 10개보다 적으면(맨 아래쪽을 비워 둠) 그 사이 번호는 비어 있다. 10위 밖이 올라와 채우지 않는다
            Map<TrendRanking, Integer> ranks = new IdentityHashMap<>();
            for (int index = 0; index < targets.size(); index++) {
                if (targets.get(index) != null) {
                    ranks.put(targets.get(index), index + 1);
                }
            }
            for (int index = 0; index < hidden.size(); index++) {
                ranks.put(hidden.get(index), SHOWN_RANKINGS + index + 1);
            }
            boolean moving = false;
            for (Map.Entry<TrendRanking, Integer> entry : ranks.entrySet()) {
                if (entry.getKey().getRank() != entry.getValue()) {
                    entry.getKey().changeRank(-entry.getValue());
                    moving = true;
                }
            }
            if (moving) {
                rankingRepository.flush();
            }
            ranks.forEach(TrendRanking::changeRank);
            for (int index = 0; index < targets.size(); index++) {
                if (targets.get(index) != null) {
                    targets.get(index).changeKeyword(rankings.get(index).keyword());
                }
            }
            rankingRepository.flush();

            for (int index = 0; index < rankings.size(); index++) {
                RankingDraft draft = rankings.get(index);
                TrendRanking target = targets.get(index);
                if (target == null) {
                    TrendRanking created = rankingRepository.save(TrendRanking.create(category.getId(), platform,
                            index + 1, draft.keyword(), startedAt, snapshotAt));
                    saveLinks(created.getId(), draft.links(), 0);
                } else if (promoted.contains(target)) {
                    appendLinks(target.getId(), draft.links());
                } else {
                    updateLinks(target.getId(), draft.links(), linksByRanking.getOrDefault(target.getId(), List.of()));
                }
            }
            rankingRepository.flush();
        } catch (DataIntegrityViolationException e) {
            if (UniqueViolations.isUniqueViolation(e)) {
                throw new BusinessException(RankingErrorCode.RANKING_SNAPSHOT_CHANGED);
            }
            throw e;
        } catch (OptimisticLockingFailureException e) {
            // 지우거나 고칠 행을 그사이 다른 저장이 지웠다
            throw new BusinessException(RankingErrorCode.RANKING_SNAPSHOT_CHANGED);
        }
        return rankingService.getAdminSnapshot(platform.name(), category.getSlug());
    }

    @Override
    @Transactional
    public AdminRankingsNewResponse createSnapshot(String platformSlug, String categorySlug, List<RankingDraft> drafts) {
        TrendRankingCategory category = editableCategory(platformSlug, categorySlug);
        Platform platform = category.getPlatform();
        List<RankingDraft> rankings = clean(drafts);
        if (rankings.isEmpty()) {
            throw new BusinessException(RankingErrorCode.RANKING_LIST_INVALID, "순위를 하나 이상 넣어 주세요.");
        }
        if (rankings.stream().anyMatch(draft -> draft.id() != null
                || draft.links().stream().anyMatch(link -> link.id() != null))) {
            throw new BusinessException(RankingErrorCode.RANKING_LIST_INVALID, "새 수집분에는 순위·링크의 id를 넣지 않습니다.");
        }
        validate(rankings);

        LocalDateTime collectedAt = LocalDateTime.now(clock.withZone(TrendRanking.COLLECTED_AT_ZONE))
                .truncatedTo(ChronoUnit.SECONDS);
        if (rankingRepository.existsByPlatformAndCategoryIdAndCollectedAt(platform, category.getId(), collectedAt)) {
            throw new BusinessException(RankingErrorCode.RANKING_SNAPSHOT_ALREADY_EXISTS);
        }
        try {
            for (int index = 0; index < rankings.size(); index++) {
                RankingDraft draft = rankings.get(index);
                TrendRanking created = rankingRepository.save(TrendRanking.create(category.getId(), platform, index + 1,
                        draft.keyword(), null, collectedAt));
                saveLinks(created.getId(), draft.links(), 0);
            }
            rankingRepository.flush();
        } catch (DataIntegrityViolationException e) {
            // 같은 초에 두 번 저장해 위의 확인을 함께 통과했다
            if (UniqueViolations.isUniqueViolation(e)) {
                throw new BusinessException(RankingErrorCode.RANKING_SNAPSHOT_ALREADY_EXISTS);
            }
            throw e;
        }
        return AdminRankingsNewResponse.of(rankingService.getAdminSnapshot(platform.name(), category.getSlug()));
    }

    @Override
    @Transactional
    public AdminRankingsLinkResponse updateLink(Long linkId, String title, String url) {
        TrendRankingLink link = linkRepository.findById(linkId)
                .orElseThrow(() -> new BusinessException(RankingErrorCode.RANKING_LINK_NOT_FOUND));
        String stripped = url.strip();
        if (linkRepository.existsByRankingIdAndUrlAndIdNot(link.getRankingId(), stripped, linkId)) {
            throw new BusinessException(RankingErrorCode.RANKING_LINK_DUPLICATE);
        }
        link.edit(title, stripped);
        return AdminRankingsLinkResponse.from(link);
    }

    /**
     * 순위·링크를 통째로 저장할 수 있는 플랫폼·카테고리. 미분류는 수집한 키워드·링크를 그대로 두고 링크 하나씩만 고치므로
     * (updateLink, 썸네일 올리기·지우기) RANKING_UNCATEGORIZED_LOCKED
     */
    private TrendRankingCategory editableCategory(String platformSlug, String categorySlug) {
        Platform platform = Platform.fromSlug(platformSlug)
                .orElseThrow(() -> new BusinessException(RankingErrorCode.RANKING_PLATFORM_NOT_FOUND));
        TrendRankingCategory category = tabRepository.findByPlatformAndSlug(platform, categorySlug)
                .orElseThrow(() -> new BusinessException(RankingErrorCode.RANKING_CATEGORY_NOT_FOUND));
        if (category.isUncategorized()) {
            throw new BusinessException(RankingErrorCode.RANKING_UNCATEGORIZED_LOCKED);
        }
        return category;
    }

    /** 순위 id → 링크(표시 순서). 빈 id 목록이면 조회하지 않는다 */
    private Map<Long, List<TrendRankingLink>> linksOf(Collection<Long> rankingIds) {
        if (rankingIds.isEmpty()) {
            return Map.of();
        }
        return linkRepository.findByRankingIdInOrderBySortOrderAscIdAsc(rankingIds).stream()
                .collect(Collectors.groupingBy(TrendRankingLink::getRankingId, LinkedHashMap::new, Collectors.toList()));
    }

    /** 키워드 앞뒤 공백과 주소 앞뒤 공백을 지운다. 제목은 엔티티가 다듬는다(TrendRankingLink.normalizeTitle) */
    private static List<RankingDraft> clean(List<RankingDraft> drafts) {
        return drafts.stream()
                .map(draft -> new RankingDraft(draft.id(), draft.keyword().strip(), draft.links().stream()
                        .map(link -> new RankingLinkDraft(link.id(), link.title(), link.url().strip()))
                        .toList()))
                .toList();
    }

    /**
     * 목록 안에서 겹치는 것을 찾는다. 키워드는 대소문자를 무시한다(CSV 업로드가 합치는 기준과 같다, RankingImportRules.rank).
     * 주소는 한 순위 안에서만 겹치면 안 된다(같은 게시물이 여러 순위에 걸려 있을 수 있다)
     */
    private static void validate(List<RankingDraft> rankings) {
        if (rankings.size() > SHOWN_RANKINGS) {
            throw new BusinessException(RankingErrorCode.RANKING_LIST_INVALID, "순위는 10개까지 저장할 수 있습니다.");
        }
        Map<String, Integer> keywordRanks = new HashMap<>();
        Set<Long> rankingIds = new HashSet<>();
        Set<Long> linkIds = new HashSet<>();
        for (int index = 0; index < rankings.size(); index++) {
            int rank = index + 1;
            RankingDraft draft = rankings.get(index);
            Integer first = keywordRanks.putIfAbsent(keyOf(draft.keyword()), rank);
            if (first != null) {
                throw new BusinessException(RankingErrorCode.RANKING_KEYWORD_DUPLICATE,
                        first + "위와 " + rank + "위의 키워드가 같습니다: " + draft.keyword());
            }
            if (draft.id() != null && !rankingIds.add(draft.id())) {
                throw new BusinessException(RankingErrorCode.RANKING_LIST_INVALID,
                        "같은 순위가 두 번 들어 있습니다(id " + draft.id() + ").");
            }
            Set<String> urls = new HashSet<>();
            for (RankingLinkDraft link : draft.links()) {
                if (!urls.add(link.url())) {
                    throw new BusinessException(RankingErrorCode.RANKING_LINK_DUPLICATE,
                            rank + "위 " + draft.keyword() + "에 같은 주소의 링크가 두 번 있습니다: " + link.url());
                }
                if (link.id() != null && !linkIds.add(link.id())) {
                    throw new BusinessException(RankingErrorCode.RANKING_LIST_INVALID,
                            "같은 링크가 두 번 들어 있습니다(id " + link.id() + ").");
                }
            }
        }
    }

    private static String keyOf(String keyword) {
        return keyword.toLowerCase(Locale.ROOT);
    }

    /** 새 링크를 firstSortOrder부터 차례로 만든다 */
    private void saveLinks(Long rankingId, List<RankingLinkDraft> links, int firstSortOrder) {
        for (int index = 0; index < links.size(); index++) {
            RankingLinkDraft link = links.get(index);
            linkRepository.save(TrendRankingLink.create(rankingId, link.title(), link.url(), null, null, null,
                    firstSortOrder + index));
        }
    }

    /** 고친 순위의 링크: id가 있으면 제목·주소·순서를 바꾸고, 없으면 만든다. 뺀 링크는 앞에서 지웠다 */
    private void updateLinks(Long rankingId, List<RankingLinkDraft> links, List<TrendRankingLink> existing) {
        Map<Long, TrendRankingLink> byId = existing.stream()
                .collect(Collectors.toMap(TrendRankingLink::getId, Function.identity()));
        for (int index = 0; index < links.size(); index++) {
            RankingLinkDraft link = links.get(index);
            if (link.id() == null) {
                linkRepository.save(TrendRankingLink.create(rankingId, link.title(), link.url(), null, null, null, index));
                continue;
            }
            TrendRankingLink saved = byId.get(link.id());
            saved.edit(link.title(), link.url());
            saved.changeSortOrder(index);
        }
    }

    /** 끌어 올린 순위: 있던 링크는 그대로 두고, 넣은 링크 중 아직 없는 주소만 뒤에 붙인다 */
    private void appendLinks(Long rankingId, List<RankingLinkDraft> links) {
        List<TrendRankingLink> existing = linkRepository.findByRankingIdInOrderBySortOrderAscIdAsc(List.of(rankingId));
        Set<String> urls = existing.stream().map(TrendRankingLink::getUrl).collect(Collectors.toCollection(HashSet::new));
        int next = existing.stream().mapToInt(TrendRankingLink::getSortOrder).max().orElse(-1) + 1;
        for (RankingLinkDraft link : links) {
            if (urls.add(link.url())) {
                linkRepository.save(TrendRankingLink.create(rankingId, link.title(), link.url(), null, null, null, next++));
            }
        }
    }
}
