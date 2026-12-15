package com.trendizm.backend.ranking.application.port;

import com.trendizm.backend.ranking.application.dto.AdminRankingsCategoriesResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsServerResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsTabsResponse;
import com.trendizm.backend.ranking.application.dto.RankingLinkSourceResponse;
import com.trendizm.backend.ranking.application.dto.RankingsResponse;
import com.trendizm.backend.ranking.application.dto.RankingsTabsResponse;
import com.trendizm.backend.ranking.application.dto.command.RankingCategoryDraft;
import com.trendizm.backend.ranking.application.dto.command.RankingImportRow;
import java.util.List;

public interface RankingService {

    /**
     * 플랫폼·카테고리의 가장 최근 스냅샷(1~10위). platform과 category는 slug다(예: youtube, challenge).
     * 없는 플랫폼·카테고리(미분류 포함)면 예외를 던지고, 아직 수집하지 않았으면 빈 스냅샷을 준다.
     */
    RankingsResponse getLatestSnapshot(String platform, String category);

    /**
     * 순위 화면의 탭. 플랫폼은 늘 전체(enum 선언 순서)를 준다. 카테고리는 platform(slug)을 주면 그 플랫폼의 것(미분류 제외, sort_order 순이고 번호가 없으면 그 뒤에 id 순)이고,
     * null이면 빈 목록이다. 없는 플랫폼이면 RANKING_PLATFORM_NOT_FOUND
     */
    RankingsTabsResponse getTabs(String platform);

    /**
     * 관리자 화면의 최신 스냅샷(GET /api/admin/rankings). getLatestSnapshot과 같지만 미분류 카테고리도 주고,
     * 1~10위만이 아니라 그 스냅샷의 순위를 모두(10위 밖 포함, 링크 포함) 준다. 편집판이 10위 밖 키워드 목록을 보이고,
     * 그 순위를 끌어다 1~10위의 빈 줄에 넣을 수 있게 하기 위해서다. 없는 플랫폼·카테고리(다른 플랫폼의 카테고리 포함)면 예외를 던진다
     */
    AdminRankingsResponse getAdminSnapshot(String platform, String category);

    /**
     * 관리자 화면의 탭(GET /api/admin/rankings/tabs). getTabs와 같지만 카테고리에 미분류도 넣는다.
     * 미분류는 id와 관계없이 맨 뒤다
     */
    AdminRankingsTabsResponse getAdminTabs(String platform);

    /**
     * 카테고리 편집 모달의 '적용'(관리자). platform은 slug이고, categories는 미분류를 뺀 그 플랫폼의 카테고리를 보일 순서대로 담는다.
     * id가 있는 줄은 그 카테고리의 slug·title을 바꾸고, id가 없는 줄은 새로 만들고, 목록에 없는 기존 카테고리는 지운다.
     * 순서 번호(sort_order)는 목록 순서대로 1부터 매긴다. 한 트랜잭션이라 하나라도 실패하면 아무것도 바뀌지 않는다.
     * createUncategorized가 true이고 그 플랫폼에 미분류가 없으면 미분류(이름 "미분류")를 만든다. 이미 있으면 그대로 둔다.
     * 바꾼 뒤의 관리자 탭(getAdminTabs와 같다)을 준다.
     * - 없는 플랫폼이면 RANKING_PLATFORM_NOT_FOUND, 그 플랫폼에 없는 id면 RANKING_CATEGORY_NOT_FOUND
     * - 같은 id가 두 번이면 RANKING_CATEGORY_LIST_INVALID. 카테고리 개수에는 한도가 없다
     * - 미분류 id나 slug uncategorized가 있으면 RANKING_CATEGORY_LOCKED
     * - 같은 slug·title이 생기면 RANKING_CATEGORY_SLUG_DUPLICATE·RANKING_CATEGORY_TITLE_DUPLICATE
     * - 지울 카테고리에 저장된 순위가 있으면 RANKING_CATEGORY_IN_USE
     */
    AdminRankingsCategoriesResponse saveCategories(String platform, List<RankingCategoryDraft> categories, boolean createUncategorized);

    /**
     * 순위 CSV(관리자 업로드)를 저장한다. 틀린 줄이 있거나 같은 수집 결과를 이미 올렸으면 아무것도 저장하지 않고 예외를 던진다.
     * DB에 없는 카테고리와 순위가 빈 줄은 건너뛰고 결과의 skipped로 알린다.
     */
    AdminRankingsResponse.Import importRankings(List<RankingImportRow> rows);

    /**
     * 서버에 남은 그 플랫폼의 가장 최근 수집 결과 CSV(저장하지 않는다). platform은 slug다(예: instagram).
     * 없는 플랫폼이면 RANKING_PLATFORM_NOT_FOUND, 수집 결과 폴더가 없으면 RANKING_SERVER_CSV_NOT_FOUND,
     * 업로드 한도(5MB)보다 크면 RANKING_CSV_TOO_LARGE
     */
    AdminRankingsServerResponse getServerCsv(String platform);

    /**
     * 저장된 순위 링크 전부(스냅샷·순위·카테고리와 관계없이). 최근에 저장한 링크부터(id 내림차순) 준다.
     * 같은 주소가 여러 순위에 걸려 있으면 그만큼 여러 번 나온다. 트렌드 피드 수집(feed)이 대상을 고를 때 쓴다
     */
    List<RankingLinkSourceResponse> getAllLinks();
}
