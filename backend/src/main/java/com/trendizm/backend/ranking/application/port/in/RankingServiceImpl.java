package com.trendizm.backend.ranking.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.ranking.application.dto.AdminRankingsCategoriesResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsTabsResponse;
import com.trendizm.backend.ranking.application.dto.command.RankingCategoryDraft;
import com.trendizm.backend.ranking.application.dto.RankingCategoryResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsResponse.Import.MergedKeyword;
import com.trendizm.backend.ranking.application.dto.AdminRankingsResponse.Import.SkippedRow;
import com.trendizm.backend.ranking.application.dto.RankingLinkResponse;
import com.trendizm.backend.ranking.application.dto.RankingLinkSourceResponse;
import com.trendizm.backend.ranking.application.dto.RankingResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsServerResponse;
import com.trendizm.backend.ranking.application.dto.RankingsResponse;
import com.trendizm.backend.ranking.application.dto.RankingsTabsResponse;
import com.trendizm.backend.ranking.application.dto.RankingsTabsResponse.PlatformTab;
import com.trendizm.backend.ranking.application.dto.command.RankingImportRow;
import com.trendizm.backend.ranking.application.exception.RankingErrorCode;
import com.trendizm.backend.ranking.application.port.RankingService;
import com.trendizm.backend.ranking.application.port.in.lib.RankingImportRules;
import com.trendizm.backend.ranking.application.port.in.lib.RankingImportRules.ParsedLink;
import com.trendizm.backend.ranking.application.port.in.lib.RankingImportRules.ParsedRow;
import com.trendizm.backend.ranking.application.port.in.lib.RankingImportRules.RankedKeyword;
import com.trendizm.backend.ranking.application.port.in.lib.RankingImportRules.RankedSnapshot;
import com.trendizm.backend.ranking.application.port.in.lib.UniqueViolations;
import com.trendizm.backend.ranking.application.port.out.RankingTabRepository;
import com.trendizm.backend.ranking.application.port.out.RankingLinkRepository;
import com.trendizm.backend.ranking.application.port.out.RankingRepository;
import com.trendizm.backend.ranking.application.port.out.external.RankingSnapshotFile;
import com.trendizm.backend.ranking.application.port.out.external.RankingSnapshotFiles;
import com.trendizm.backend.ranking.domain.entity.TrendRanking;
import com.trendizm.backend.ranking.domain.entity.TrendRankingCategory;
import com.trendizm.backend.ranking.domain.entity.TrendRankingLink;
import com.trendizm.backend.ranking.domain.enums.Platform;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RankingServiceImpl implements RankingService {

    /**
     * 서버에서 가져오는 순위 CSV의 최대 크기. 업로드 한도(RankingCsvReader.MAX_BYTES)와 같다.
     * 가져온 CSV는 화면이 업로드로 다시 올리므로, 이보다 크면 가져와도 올릴 수 없다
     */
    static final int MAX_SERVER_CSV_BYTES = 5 * 1024 * 1024;

    private final RankingRepository rankingRepository;
    private final RankingTabRepository tabRepository;
    private final RankingLinkRepository linkRepository;
    private final RankingSnapshotFiles snapshotFiles;

    /**
     * 카테고리 slug로 trend_ranking_categories를 찾고, 그 id(trend_rankings.category_id)로 순위를 찾는다.
     * 가장 최근 collectedAt을 찾고, 그 스냅샷의 1~10위(관리자 조회는 전부)와 순위별 링크를 각각 한 번에 가져온다.
     * startedAt은 순위 행마다 저장되지만 한 스냅샷 안에서는 같은 값이라 첫 순위의 값을 쓴다.
     * 미분류 카테고리와 다른 플랫폼의 카테고리는 없는 카테고리와 같이 404다.
     * 범위(최신 스냅샷, 1~10위, 미분류 제외)를 바꾸면 썸네일 갱신 대상(RankingLinkRepository.findRankedLinks)도 맞춘다.
     */
    @Override
    public RankingsResponse getLatestSnapshot(String platformSlug, String categorySlug) {
        return latestSnapshot(platformSlug, categorySlug, false);
    }

    /** 관리자 화면용. getLatestSnapshot과 같지만 미분류 카테고리도 주고, 10위 밖의 순위도 모두 준다 */
    @Override
    public AdminRankingsResponse getAdminSnapshot(String platformSlug, String categorySlug) {
        return AdminRankingsResponse.of(latestSnapshot(platformSlug, categorySlug, true));
    }

    /** admin이면 미분류 카테고리도 찾고, 스냅샷의 순위를 모두 준다. 아니면 미분류는 없는 카테고리이고 1~10위만 준다 */
    private RankingsResponse latestSnapshot(String platformSlug, String categorySlug, boolean admin) {
        Platform platform = Platform.fromSlug(platformSlug)
                .orElseThrow(() -> new BusinessException(RankingErrorCode.RANKING_PLATFORM_NOT_FOUND));
        Long categoryId = tabRepository.findByPlatformAndSlug(platform, categorySlug)
                .filter(category -> admin || !category.isUncategorized())
                .map(TrendRankingCategory::getId)
                .orElseThrow(() -> new BusinessException(RankingErrorCode.RANKING_CATEGORY_NOT_FOUND));

        Optional<TrendRanking> latest =
                rankingRepository.findFirstByPlatformAndCategoryIdOrderByCollectedAtDesc(platform, categoryId);
        if (latest.isEmpty()) {
            return new RankingsResponse(platform.name(), categoryId, null, null, List.of());
        }

        LocalDateTime collectedAt = latest.get().getCollectedAt();
        List<TrendRanking> rankings = admin
                ? rankingRepository.findByPlatformAndCategoryIdAndCollectedAtOrderByRankAsc(platform, categoryId, collectedAt)
                : rankingRepository.findByPlatformAndCategoryIdAndCollectedAtAndRankLessThanEqualOrderByRankAsc(
                        platform, categoryId, collectedAt, TrendRanking.MAX_SHOWN_RANK);
        Map<Long, List<RankingLinkResponse>> linksByRankingId = linkRepository
                .findByRankingIdInOrderBySortOrderAscIdAsc(rankings.stream().map(TrendRanking::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(TrendRankingLink::getRankingId,
                        Collectors.mapping(RankingLinkResponse::from, Collectors.toList())));

        TrendRanking first = rankings.getFirst();
        List<RankingResponse> responses = rankings.stream()
                .map(ranking -> RankingResponse.from(ranking)
                        .withLinks(linksByRankingId.getOrDefault(ranking.getId(), List.of())))
                .toList();
        return new RankingsResponse(platform.name(), categoryId, first.getStartedAt(), first.getCollectedAt(), responses);
    }

    /**
     * 플랫폼은 enum 선언 순서로 늘 모두 준다. 카테고리는 platform을 주면 그 플랫폼의 것(미분류 제외, sort_order 순이고 번호가 없으면 그 뒤에 id 순)이고,
     * 주지 않으면 빈 목록이다. 카테고리가 없는 플랫폼도 빈 목록이다
     */
    @Override
    public RankingsTabsResponse getTabs(String platformSlug) {
        return tabs(platformSlug, false);
    }

    /** 관리자 화면용. getTabs와 같지만 카테고리에 미분류도 넣는다. 미분류는 id와 관계없이 맨 뒤다 */
    @Override
    public AdminRankingsTabsResponse getAdminTabs(String platformSlug) {
        return AdminRankingsTabsResponse.of(tabs(platformSlug, true));
    }

    private RankingsTabsResponse tabs(String platformSlug, boolean includeUncategorized) {
        List<PlatformTab> platforms = Arrays.stream(Platform.values()).map(PlatformTab::from).toList();
        if (platformSlug == null) {
            return new RankingsTabsResponse(platforms, List.of());
        }
        Platform platform = Platform.fromSlug(platformSlug)
                .orElseThrow(() -> new BusinessException(RankingErrorCode.RANKING_PLATFORM_NOT_FOUND));
        List<RankingCategoryResponse> categories = tabRepository.findByPlatformOrderByIdAsc(platform).stream()
                .filter(category -> includeUncategorized || !category.isUncategorized())
                // 미분류는 맨 뒤, 그 밖은 sort_order 순이고 번호가 없으면 뒤로 간다. 같으면 id 순(쿼리 순서, 안정 정렬)이다.
                // 번호 없는 것의 위치를 DB마다 다른 NULL 정렬에 맡기지 않으려고 여기서 정렬한다
                .sorted(Comparator.comparing(TrendRankingCategory::isUncategorized)
                        .thenComparing(TrendRankingCategory::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(RankingCategoryResponse::from)
                .toList();
        return new RankingsTabsResponse(platforms, categories);
    }

    /**
     * 카테고리 편집 '적용'. 먼저 모든 값을 검사하고(바뀐 뒤의 목록 기준), 통과하면 지우기 → 고치기 → 만들기 순서로 반영한다.
     * UNIQUE((platform, slug), (platform, title))는 문장마다 검사돼서, 두 카테고리의 slug를 서로 바꾸거나
     * 지운 카테고리의 slug를 새 카테고리가 쓰면 순서에 따라 막힌다. 그래서 고칠 카테고리는 잠시 겹치지 않는 값으로 바꿔 보내고(flush)
     * 그다음 원래 바꿀 값으로 바꾼다. 새 카테고리는 그 뒤에 만든다(IDENTITY라 save가 바로 INSERT한다).
     * 거의 동시에 다른 관리자가 같은 값을 넣어 검사를 함께 통과하면 UNIQUE가 막고, 그때는 SLUG_DUPLICATE로 알린다
     */
    @Override
    @Transactional
    public AdminRankingsCategoriesResponse saveCategories(String platformSlug, List<RankingCategoryDraft> drafts,
            boolean createUncategorized) {
        Platform platform = Platform.fromSlug(platformSlug)
                .orElseThrow(() -> new BusinessException(RankingErrorCode.RANKING_PLATFORM_NOT_FOUND));
        List<TrendRankingCategory> existing = tabRepository.findByPlatformOrderByIdAsc(platform);
        Optional<TrendRankingCategory> uncategorized = existing.stream().filter(TrendRankingCategory::isUncategorized).findFirst();
        Map<Long, TrendRankingCategory> editable = existing.stream()
                .filter(category -> !category.isUncategorized())
                .collect(Collectors.toMap(TrendRankingCategory::getId, Function.identity()));
        List<RankingCategoryDraft> categories = drafts.stream()
                .map(draft -> new RankingCategoryDraft(draft.id(), draft.slug(), draft.title().strip()))
                .toList();
        // 미분류는 없을 때만 만든다. 이미 있으면 요청을 그대로 둔다(같은 화면을 두 번 적용해도 같은 결과)
        boolean creatingUncategorized = createUncategorized && uncategorized.isEmpty();
        validateDrafts(categories, editable, uncategorized.orElse(null), creatingUncategorized);

        Set<Long> keptIds = categories.stream().map(RankingCategoryDraft::id).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        List<TrendRankingCategory> removed = editable.values().stream()
                .filter(category -> !keptIds.contains(category.getId()))
                .sorted(Comparator.comparing(TrendRankingCategory::getId))
                .toList();
        for (TrendRankingCategory category : removed) {
            if (rankingRepository.existsByCategoryId(category.getId())) {
                throw new BusinessException(RankingErrorCode.RANKING_CATEGORY_IN_USE,
                        "저장된 순위가 있는 카테고리는 지울 수 없습니다: " + category.getTitle());
            }
        }

        try {
            removed.forEach(tabRepository::delete);
            List<RankingCategoryDraft> renamed = categories.stream()
                    .filter(draft -> draft.id() != null)
                    .filter(draft -> {
                        TrendRankingCategory category = editable.get(draft.id());
                        return !category.getSlug().equals(draft.slug()) || !category.getTitle().equals(draft.title());
                    })
                    .toList();
            // 1단계: 바꿀 카테고리를 잠시 다른 카테고리와 겹치지 않는 값으로 바꾼다.
            // slug에는 요청이 받지 않는 _를, title에는 요청이 받지 않는 제어 문자(\u0001, PostgreSQL에 저장할 수 있다)를 넣어 사용자 값과 겹치지 않는다
            for (RankingCategoryDraft draft : renamed) {
                editable.get(draft.id()).rename("_renaming_" + draft.id(), "\u0001renaming " + draft.id());
            }
            tabRepository.flush();
            // 2단계: 원래 바꿀 값과 순서 번호
            for (int index = 0; index < categories.size(); index++) {
                RankingCategoryDraft draft = categories.get(index);
                if (draft.id() != null) {
                    TrendRankingCategory category = editable.get(draft.id());
                    category.rename(draft.slug(), draft.title());
                    category.changeSortOrder(index + 1);
                }
            }
            tabRepository.flush();
            for (int index = 0; index < categories.size(); index++) {
                RankingCategoryDraft draft = categories.get(index);
                if (draft.id() == null) {
                    TrendRankingCategory created = TrendRankingCategory.create(platform, draft.slug(), draft.title());
                    created.changeSortOrder(index + 1);
                    tabRepository.save(created);
                }
            }
            if (creatingUncategorized) {
                tabRepository.save(TrendRankingCategory.createUncategorized(platform));
            }
            tabRepository.flush();
        } catch (DataIntegrityViolationException e) {
            if (UniqueViolations.isUniqueViolation(e)) {
                throw new BusinessException(RankingErrorCode.RANKING_CATEGORY_SLUG_DUPLICATE);
            }
            throw e;
        }
        return AdminRankingsCategoriesResponse.of(tabs(platformSlug, true));
    }

    /**
     * 적용할 목록을 바뀐 뒤의 모습으로 검사한다. 미분류는 목록에 없지만 그 slug·title과도 겹치면 안 된다.
     * 미분류를 새로 만들면(creatingUncategorized) 그 이름("미분류")과도 겹치면 안 된다
     */
    private static void validateDrafts(List<RankingCategoryDraft> categories, Map<Long, TrendRankingCategory> editable,
                                       TrendRankingCategory uncategorized, boolean creatingUncategorized) {
        Set<Long> ids = new HashSet<>();
        Set<String> slugs = new HashSet<>();
        Set<String> titles = new HashSet<>();
        if (uncategorized != null) {
            titles.add(uncategorized.getTitle());
        }
        if (creatingUncategorized) {
            titles.add(TrendRankingCategory.UNCATEGORIZED_TITLE);
        }
        for (RankingCategoryDraft draft : categories) {
            if (draft.id() != null) {
                if (uncategorized != null && draft.id().equals(uncategorized.getId())) {
                    throw new BusinessException(RankingErrorCode.RANKING_CATEGORY_LOCKED);
                }
                if (!editable.containsKey(draft.id())) {
                    throw new BusinessException(RankingErrorCode.RANKING_CATEGORY_NOT_FOUND);
                }
                if (!ids.add(draft.id())) {
                    throw new BusinessException(RankingErrorCode.RANKING_CATEGORY_LIST_INVALID);
                }
            }
            if (TrendRankingCategory.UNCATEGORIZED_SLUG.equals(draft.slug())) {
                throw new BusinessException(RankingErrorCode.RANKING_CATEGORY_LOCKED);
            }
            if (!slugs.add(draft.slug())) {
                throw new BusinessException(RankingErrorCode.RANKING_CATEGORY_SLUG_DUPLICATE,
                        "같은 주소 이름(slug)이 두 번 있습니다: " + draft.slug());
            }
            if (!titles.add(draft.title())) {
                throw new BusinessException(RankingErrorCode.RANKING_CATEGORY_TITLE_DUPLICATE,
                        "같은 이름이 두 번 있습니다: " + draft.title());
            }
        }
    }

    /**
     * 순위 CSV를 저장한다. 파일 전체가 한 트랜잭션이다.
     * 1. 줄마다 값을 검사한다. 틀린 줄이 있으면 아무것도 저장하지 않고 줄 번호와 이유를 모두 알린다 (RankingImportRules.parse).
     * 2. 카테고리가 DB에 없거나 순위 칸이 빈 줄은 건너뛰고 skipped로 알린다.
     * 3. 플랫폼·카테고리마다 한 스냅샷이다. 같은 수집 시각의 스냅샷이 하나라도 이미 있으면 파일 전체를 거부한다.
     * 4. 스냅샷마다 중복 키워드를 합치고 순위를 다시 매긴 뒤(RankingImportRules.rank) 순위와 관련 링크를 저장한다.
     */
    @Override
    @Transactional
    public AdminRankingsResponse.Import importRankings(List<RankingImportRow> rows) {
        List<ParsedRow> parsed = RankingImportRules.parse(rows);
        LocalDateTime collectedAt = parsed.getFirst().collectedAt();

        // 카테고리는 플랫폼마다 따로 있어서 (platform, title)로 찾는다. 같은 플랫폼 안에서 title은 겹치지 않는다(엔티티 제약)
        Map<CategoryKey, TrendRankingCategory> categories = tabRepository
                .findByPlatformInAndTitleIn(
                        parsed.stream().map(ParsedRow::platform).distinct().toList(),
                        parsed.stream().map(ParsedRow::category).distinct().toList())
                .stream()
                .collect(Collectors.toMap(category -> new CategoryKey(category.getPlatform(), category.getTitle()),
                        Function.identity()));
        List<SkippedRow> skipped = new ArrayList<>();
        Map<SnapshotKey, List<ParsedRow>> snapshots = new LinkedHashMap<>();
        for (ParsedRow row : parsed) {
            TrendRankingCategory category = categories.get(new CategoryKey(row.platform(), row.category()));
            if (category == null) {
                skipped.add(new SkippedRow(row.line(), row.category(), row.keyword(), "카테고리가 없습니다."));
            } else if (row.rank() == null) {
                skipped.add(new SkippedRow(row.line(), row.category(), row.keyword(), "순위가 비어 있습니다."));
            } else {
                snapshots.computeIfAbsent(new SnapshotKey(row.platform(), category.getId(), category.getTitle()),
                        key -> new ArrayList<>()).add(row);
            }
        }

        List<String> existing = snapshots.keySet().stream()
                .filter(key -> rankingRepository.existsByPlatformAndCategoryIdAndCollectedAt(
                        key.platform(), key.categoryId(), collectedAt))
                .map(key -> key.platform().name() + "·" + key.categoryTitle())
                .toList();
        if (!existing.isEmpty()) {
            throw new BusinessException(RankingErrorCode.RANKING_SNAPSHOT_ALREADY_EXISTS,
                    "이미 올린 수집 결과입니다 (collected_at " + collectedAt + "): " + String.join(", ", existing));
        }

        List<MergedKeyword> merged = new ArrayList<>();
        int rankingCount = 0;
        int linkCount = 0;
        try {
            for (Map.Entry<SnapshotKey, List<ParsedRow>> snapshot : snapshots.entrySet()) {
                RankedSnapshot ranked = RankingImportRules.rank(snapshot.getValue());
                merged.addAll(ranked.merged());
                for (RankedKeyword keyword : ranked.rankings()) {
                    ParsedRow row = keyword.row();
                    TrendRanking saved = rankingRepository.save(TrendRanking.create(snapshot.getKey().categoryId(),
                            row.platform(), keyword.rank(), keyword.keyword(), row.startedAt(), row.collectedAt()));
                    rankingCount++;
                    List<ParsedLink> links = row.links();
                    for (int sortOrder = 0; sortOrder < links.size(); sortOrder++) {
                        ParsedLink link = links.get(sortOrder);
                        linkRepository.save(TrendRankingLink.create(saved.getId(), link.title(), link.url(), null,
                                link.description(), link.publishedAt(), sortOrder));
                        linkCount++;
                    }
                }
            }
        } catch (DataIntegrityViolationException e) {
            // 같은 파일을 거의 동시에 두 번 올려 위의 확인을 함께 통과하면, 스냅샷 순위 UNIQUE가 막는다.
            // NOT NULL 등 다른 제약 위반은 중복 업로드가 아니므로 그대로 던진다(DB 칼럼이 엔티티와 다를 때 등)
            if (UniqueViolations.isUniqueViolation(e)) {
                throw new BusinessException(RankingErrorCode.RANKING_SNAPSHOT_ALREADY_EXISTS);
            }
            throw e;
        }
        return new AdminRankingsResponse.Import(collectedAt, rankingCount, linkCount, skipped, merged);
    }

    /**
     * 수집 결과 폴더에서 그 플랫폼의 가장 최근 CSV를 찾는다(RankingSnapshotFiles). 저장하지 않고 내용만 준다.
     * 화면이 받은 내용을 파일로 만들어 업로드(importRankings)로 올리므로, 형식 검사는 그때 한다.
     * 내용은 UTF-8로 읽는다. 맨 앞의 BOM은 그대로 두고 업로드할 때 RankingCsvReader가 지운다
     */
    @Override
    public AdminRankingsServerResponse getServerCsv(String platformSlug) {
        Platform platform = Platform.fromSlug(platformSlug)
                .orElseThrow(() -> new BusinessException(RankingErrorCode.RANKING_PLATFORM_NOT_FOUND));
        RankingSnapshotFile file = snapshotFiles.findLatest(platform, MAX_SERVER_CSV_BYTES)
                .orElseThrow(() -> new BusinessException(RankingErrorCode.RANKING_SERVER_CSV_NOT_FOUND));
        if (file.content().length > MAX_SERVER_CSV_BYTES) {
            throw new BusinessException(RankingErrorCode.RANKING_CSV_TOO_LARGE);
        }
        return new AdminRankingsServerResponse(file.folder(), file.filename(), new String(file.content(), StandardCharsets.UTF_8));
    }

    @Override
    public List<RankingLinkSourceResponse> getAllLinks() {
        return linkRepository.findAllSources();
    }

    /** CSV 한 줄의 카테고리를 찾는 키. 카테고리는 플랫폼마다 따로 있다 */
    private record CategoryKey(Platform platform, String title) {
    }

    /** 플랫폼·카테고리 하나가 한 스냅샷이다(수집 시각은 파일 전체가 같다) */
    private record SnapshotKey(Platform platform, Long categoryId, String categoryTitle) {
    }
}
