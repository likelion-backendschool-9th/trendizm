package com.trendizm.backend.ranking.application.port;

import com.trendizm.backend.ranking.application.dto.AdminRankingsLinkResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsNewResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsResponse;
import com.trendizm.backend.ranking.application.dto.command.RankingDraft;
import java.time.LocalDateTime;
import java.util.List;

/** 관리자 순위 편집판(/admin/ranking)의 저장. 조회는 RankingService, 썸네일 올리기는 RankingThumbnailService가 한다 */
public interface RankingEditService {

    /**
     * 편집판 위쪽 '적용'. platform·category는 slug이고, 그 카테고리의 가장 최근 스냅샷(수집 시각 collectedAt)의 1~10위를
     * rankings(1위부터, 10개까지)로 바꾼다. 한 트랜잭션이라 하나라도 실패하면 아무것도 바뀌지 않는다.
     * - id가 있는 순위·링크는 고치고, 없는 것은 만든다. 1~10위 중 목록에 없는 순위와 고친 순위에서 뺀 링크는 지운다.
     * - id는 10위 밖의 순위여도 된다. 그 순위를 목록의 자리로 끌어 올리고, 링크도 1~10위처럼 고친다
     *   (편집판에서 10위 밖 키워드를 끌어다 빈 줄에 넣으면 그 순위를 id로 보낸다).
     * - 목록에 없는 10위 밖의 순위는 그대로 두고 11위부터 번호를 다시 매긴다. 목록이 10개보다 적으면 그 뒤 순위(예: 10위)는
     *   빈 채로 남는다. 10위 밖이 올라와 채우지 않는다.
     * - 목록이 비면(1~10위를 모두 비움) RANKING_LIST_INVALID다. 화면에 순위가 하나도 나오지 않게 되기 때문이다.
     * - id 없이 넣은 키워드가 10위 밖에 있으면(대소문자 무시) 그 순위를 링크와 함께 끌어 올리고, 넣은 링크를 뒤에 붙인다.
     * 저장한 뒤의 스냅샷(관리자 조회와 같다)을 준다.
     * - 없는 플랫폼·카테고리면 RANKING_PLATFORM_NOT_FOUND·RANKING_CATEGORY_NOT_FOUND, 스냅샷이 없으면 RANKING_SNAPSHOT_NOT_FOUND
     * - 미분류면 RANKING_UNCATEGORIZED_LOCKED. 미분류는 링크 하나씩(updateLink, 썸네일 올리기·지우기)만 고친다
     * - 가장 최근 스냅샷이 collectedAt이 아니거나, id가 그 스냅샷의 순위·그 순위의 링크가 아니면 RANKING_SNAPSHOT_CHANGED
     * - 같은 id가 두 번이면 RANKING_LIST_INVALID, 같은 키워드가 두 번이면 RANKING_KEYWORD_DUPLICATE,
     *   한 순위에 같은 주소가 두 번이면 RANKING_LINK_DUPLICATE
     */
    AdminRankingsResponse saveBoard(String platform, String category, LocalDateTime collectedAt, List<RankingDraft> rankings);

    /**
     * 새 수집분을 만든다('새 컬렉션 일자 추가' 뒤 '적용'). 수집 시각은 지금(한국 시각, 초까지)이고 집계 시작(startedAt)은 없다.
     * 만든 뒤에는 이것이 가장 최근 스냅샷이다. 저장한 스냅샷을 준다.
     * - 미분류면 RANKING_UNCATEGORIZED_LOCKED(saveBoard와 같다)
     * - 순위가 없거나 id가 들어 있으면 RANKING_LIST_INVALID, 같은 키워드·주소 규칙은 saveBoard와 같다
     * - 같은 시각의 스냅샷이 이미 있으면 RANKING_SNAPSHOT_ALREADY_EXISTS
     */
    AdminRankingsNewResponse createSnapshot(String platform, String category, List<RankingDraft> rankings);

    /**
     * 링크 하나의 제목·주소를 바꾼다(링크 줄의 체크 버튼). 제목이 비면 제목 없는 링크가 된다.
     * - 없는 링크면 RANKING_LINK_NOT_FOUND, 같은 순위에 같은 주소의 다른 링크가 있으면 RANKING_LINK_DUPLICATE
     */
    AdminRankingsLinkResponse updateLink(Long linkId, String title, String url);
}
