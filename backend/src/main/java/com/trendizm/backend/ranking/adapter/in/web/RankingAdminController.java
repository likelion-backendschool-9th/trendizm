package com.trendizm.backend.ranking.adapter.in.web;

import com.trendizm.backend.ranking.adapter.in.web.dto.CreateRankingSnapshotRequest;
import com.trendizm.backend.ranking.adapter.in.web.dto.SaveRankingBoardRequest;
import com.trendizm.backend.ranking.adapter.in.web.dto.SaveRankingCategoriesRequest;
import com.trendizm.backend.ranking.adapter.in.web.dto.UpdateRankingLinkRequest;
import com.trendizm.backend.ranking.application.dto.AdminRankingsCategoriesResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsLinkResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsLinkThumbnailResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsNewResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsServerResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsSnapshotsRankedResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsTabsResponse;
import com.trendizm.backend.ranking.application.port.RankingEditService;
import com.trendizm.backend.ranking.application.port.RankingService;
import com.trendizm.backend.ranking.application.port.RankingThumbnailService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 트렌드 순위 관리 (관리자). /api/admin/**은 ADMIN만 쓸 수 있다 (auth/adapter/out/security/SecurityConfig).
 * 브라우저는 Next 서버(BFF)를 거쳐 부른다.
 * CSV 업로드는 본문을 CSV 파일 내용 그대로 Content-Type: text/csv로 보낸다.
 * multipart(파일 업로드 폼)로 받지 않는다. multipart 파싱은 JDK Base64 디코더를 거친다 (AGENTS.md Java4Shell).
 * CSV 형식은 python/ranking/instagram/instagram_keyword_pipeline.py가 만드는 ranking_instagram.csv다.
 */
@RestController
@RequestMapping("/api/admin/rankings")
@RequiredArgsConstructor
public class RankingAdminController {

    /** MediaType에 webp 상수가 없다 */
    private static final String IMAGE_WEBP_VALUE = "image/webp";

    private final RankingService rankingService;
    private final RankingEditService rankingEditService;
    private final RankingThumbnailService rankingThumbnailService;

    /**
     * 관리자 화면의 탭. 예: GET /api/admin/rankings/tabs?platform=instagram
     * 공개 탭(GET /api/rankings/tabs)과 같지만 카테고리에 미분류(slug uncategorized)도 넣고, 미분류는 맨 뒤에 둔다.
     * platform을 주지 않으면 카테고리는 빈 목록이다. 없는 platform이면 404 RANKING_PLATFORM_NOT_FOUND
     */
    @GetMapping("/tabs")
    public AdminRankingsTabsResponse getTabs(@RequestParam(required = false) String platform) {
        return rankingService.getAdminTabs(platform);
    }

    /**
     * 관리자 화면의 최신 스냅샷(순위 전부와 관련 링크). 예: GET /api/admin/rankings?platform=instagram&amp;category=uncategorized
     * 공개 조회(GET /api/rankings)와 같은 모양이지만 미분류 카테고리도 주고, 1~10위만이 아니라 10위 밖의 순위도 모두 준다.
     * platform·category가 없으면 400 INVALID_INPUT, 없는 값(다른 플랫폼의 카테고리 포함)이면 404
     */
    @GetMapping
    public AdminRankingsResponse getSnapshot(@RequestParam String platform, @RequestParam String category) {
        return rankingService.getAdminSnapshot(platform, category);
    }

    /**
     * 카테고리 편집 모달의 '적용'. 예: PUT /api/admin/rankings/categories?platform=instagram
     * { "categories": [ { "id": 3, "slug": "challenge", "title": "챌린지" }, { "slug": "k-pop", "title": "케이팝" } ] }
     * 미분류를 뺀 그 플랫폼의 카테고리를 보일 순서대로 모두 보낸다. id가 있으면 고치고, 없으면 만들고, 목록에 없는 것은 지운다.
     * "createUncategorized": true를 함께 보내면 미분류가 없는 플랫폼에 미분류("미분류", slug uncategorized)를 만든다.
     * 순서 번호는 목록 순서대로 1부터다. 한 트랜잭션이라 하나라도 실패하면 아무것도 바뀌지 않는다. 바뀐 관리자 탭(GET /tabs와 같은 모양)을 준다.
     * slug를 바꾸면 예전 화면 주소(/ranking/{platform}/{예전 slug})는 404가 된다.
     * - 값이 틀리면 400 INVALID_INPUT, 없는 platform이면 404 RANKING_PLATFORM_NOT_FOUND. 카테고리 개수에는 한도가 없다
     * - 그 플랫폼에 없는 id면 404 RANKING_CATEGORY_NOT_FOUND, 미분류를 넣으면 400 RANKING_CATEGORY_LOCKED
     * - slug·title이 겹치면 409 RANKING_CATEGORY_SLUG_DUPLICATE·RANKING_CATEGORY_TITLE_DUPLICATE
     * - 지울 카테고리에 저장된 순위가 있으면 409 RANKING_CATEGORY_IN_USE
     */
    @PutMapping("/categories")
    public AdminRankingsCategoriesResponse saveCategories(@RequestParam String platform,
                                                          @Valid @RequestBody SaveRankingCategoriesRequest request) {
        return rankingService.saveCategories(platform, request.toDrafts(), request.shouldCreateUncategorized());
    }

    /**
     * 편집판 위쪽 '적용'. 예: PUT /api/admin/rankings?platform=instagram&amp;category=challenge
     * 본문은 SaveRankingBoardRequest: 고친 스냅샷의 collectedAt과, 1위부터의 순위(키워드, 링크 목록) 10개까지.
     * id가 있는 순위·링크는 고치고 없는 것은 만든다. 1~10위 중 목록에 없는 순위와 고친 순위에서 뺀 링크는 지운다.
     * id는 10위 밖의 순위여도 된다(그 순위를 목록의 자리로 끌어 올린다).
     * 목록에 없는 10위 밖의 순위는 그대로 두고 11위부터 번호를 다시 매긴다. 목록이 10개보다 적으면 그 뒤 순위는 빈 채로 남는다.
     * id 없이 넣은 키워드가 10위 밖에 있으면 그 순위를 링크와 함께 끌어 올린다. 한 트랜잭션이다.
     * 저장한 뒤의 스냅샷(GET과 같은 모양)을 준다.
     * - 값이 틀리면 400 INVALID_INPUT, 없는 platform·category면 404, 수집한 순위가 없으면 404 RANKING_SNAPSHOT_NOT_FOUND
     * - 미분류(category=uncategorized)면 400 RANKING_UNCATEGORIZED_LOCKED. 미분류 링크는 PATCH /links/{id}와 썸네일 API로만 고친다
     * - 그사이 새 수집분이 올라왔거나 보낸 id가 그 스냅샷에 없으면 409 RANKING_SNAPSHOT_CHANGED
     * - 같은 id가 두 번이면 400 RANKING_LIST_INVALID, 같은 키워드면 409 RANKING_KEYWORD_DUPLICATE,
     *   한 순위에 같은 주소가 두 번이면 409 RANKING_LINK_DUPLICATE
     */
    @PutMapping
    public AdminRankingsResponse saveBoard(@RequestParam String platform, @RequestParam String category,
                                           @Valid @RequestBody SaveRankingBoardRequest request) {
        return rankingEditService.saveBoard(platform, category, request.collectedAt(), request.toDrafts());
    }

    /**
     * '새 컬렉션 일자 추가' 뒤 '적용'. 예: POST /api/admin/rankings/new?platform=instagram&amp;category=challenge
     * 본문은 CreateRankingSnapshotRequest: 1위부터의 순위(키워드, 링크 목록) 1~10개. 수집 시각은 서버가 지금 시각(한국 시각)으로 정한다.
     * 만든 스냅샷이 가장 최근 순위가 되고, 그 스냅샷을 201로 준다.
     * - 순위가 없거나 id를 넣으면 400, 같은 키워드·주소는 PUT과 같이 409, 미분류면 400 RANKING_UNCATEGORIZED_LOCKED
     * - 같은 초에 두 번 저장하면 409 RANKING_SNAPSHOT_ALREADY_EXISTS
     */
    @PostMapping("/new")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminRankingsNewResponse createSnapshot(@RequestParam String platform, @RequestParam String category,
                                                   @Valid @RequestBody CreateRankingSnapshotRequest request) {
        return rankingEditService.createSnapshot(platform, category, request.toDrafts());
    }

    /**
     * 링크 한 줄의 체크 버튼. 예: PATCH /api/admin/rankings/links/100 { "title": "...", "url": "https://..." }
     * 제목과 주소를 바꾸고 바뀐 링크를 준다. 제목을 비우면 제목 없는 링크가 된다.
     * - 값이 틀리면 400 INVALID_INPUT, 없는 링크면 404 RANKING_LINK_NOT_FOUND,
     *   같은 순위에 같은 주소의 다른 링크가 있으면 409 RANKING_LINK_DUPLICATE
     */
    @PatchMapping("/links/{linkId}")
    public AdminRankingsLinkResponse updateLink(@PathVariable Long linkId, @Valid @RequestBody UpdateRankingLinkRequest request) {
        return rankingEditService.updateLink(linkId, request.title(), request.url());
    }

    /**
     * 링크 썸네일 직접 바꾸기. 예: PUT /api/admin/rankings/links/100/thumbnail, Content-Type: image/png, 본문은 이미지 파일 그대로.
     * multipart로 받지 않는다(CSV 업로드와 같은 이유, 위 설명). 썸네일 받아오기와 같은 폴더에 저장하고, 바뀐 링크(thumbnailUrl)를 준다.
     * - jpg·png·webp·gif 밖의 Content-Type이면 415, Content-Type과 파일 앞부분이 맞지 않으면 400 RANKING_THUMBNAIL_INVALID
     * - 5MB보다 크면 413 RANKING_THUMBNAIL_TOO_LARGE, 없는 링크면 404 RANKING_LINK_NOT_FOUND
     */
    @PutMapping(value = "/links/{linkId}/thumbnail",
            consumes = {MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE, IMAGE_WEBP_VALUE, MediaType.IMAGE_GIF_VALUE})
    public AdminRankingsLinkThumbnailResponse uploadThumbnail(@PathVariable Long linkId,
                                                              @RequestHeader(HttpHeaders.CONTENT_TYPE) String contentType,
                                                              @RequestBody byte[] image) {
        return rankingThumbnailService.uploadThumbnail(linkId, contentType, image);
    }

    /**
     * 링크 썸네일 지우기. 예: DELETE /api/admin/rankings/links/100/thumbnail
     * thumbnailUrl이 null인 링크를 준다. 저장한 파일이면 파일도 지운다. 썸네일이 없던 링크도 같은 응답이다.
     * - 없는 링크면 404 RANKING_LINK_NOT_FOUND
     */
    @DeleteMapping("/links/{linkId}/thumbnail")
    public AdminRankingsLinkThumbnailResponse deleteThumbnail(@PathVariable Long linkId) {
        return rankingThumbnailService.deleteThumbnail(linkId);
    }

    /** 바이트로 받아 UTF-8로 직접 읽는다. Content-Type에 charset이 없어도 한글이 깨지지 않는다 */
    @PostMapping(consumes = "text/csv")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminRankingsResponse.Import importRankings(@RequestBody byte[] csv) {
        return rankingService.importRankings(RankingCsvReader.read(csv));
    }

    /**
     * 서버에 남은 그 플랫폼의 가장 최근 수집 결과 CSV. 예: GET /api/admin/rankings/server?platform=instagram
     * 수집 결과 폴더({trendizm.python.pipeline.dir}/cache, 기본 ../python/cache) 아래 이름이 ranking_{platform}_{YYYYMMDD}_{HHmmss}인
     * 폴더 중 날짜·시각이 가장 늦은 폴더의 ranking_{platform}.csv다. 저장하지 않는다.
     * 화면은 받은 내용을 파일로 만들어 위의 CSV 업로드로 올린다(형식 검사도 그때 한다).
     * - platform이 없으면 400 INVALID_INPUT, 없는 slug면 404 RANKING_PLATFORM_NOT_FOUND
     * - 맞는 폴더가 없으면 404 RANKING_SERVER_CSV_NOT_FOUND, 5MB보다 크면 413 RANKING_CSV_TOO_LARGE
     */
    @GetMapping("/server")
    public AdminRankingsServerResponse getServerCsv(@RequestParam String platform) {
        return rankingService.getServerCsv(platform);
    }

    /**
     * 그 플랫폼의 화면에 나오는 순위 링크(카테고리별 최신 스냅샷 1~10위)의 썸네일을 새로 찾아 저장하는 작업을 시작한다.
     * 예: POST /api/admin/rankings/snapshots-ranked?platform=instagram. 본문은 없다.
     * platform은 slug이고 썸네일 파이프라인이 있는 플랫폼(지금은 youtube·instagram·tiktok)만 된다.
     * 파이프라인 실행과 이미지 수백 건 받기에 몇 분 걸려서, 작업은 서버에서 따로 돌고 이 요청은 시작 직후 상태를 202로 준다.
     * 진행 상황은 GET으로 본다.
     * - platform이 없으면 400 INVALID_INPUT, 없는 slug면 404 RANKING_PLATFORM_NOT_FOUND
     * - 파이프라인이 없는 플랫폼이면 400 RANKING_THUMBNAIL_PIPELINE_UNSUPPORTED
     * - 그 플랫폼의 작업이 이미 실행 중이면 409 RANKING_THUMBNAIL_REFRESH_RUNNING. 작업은 플랫폼마다 따로 돌아서,
     *   다른 플랫폼의 작업이 돌고 있어도 시작한다
     * CSV를 올린 뒤에 부른다. 이미 파일이 있는 링크는 건너뛰므로, 실패한 링크만 다시 받으려면 한 번 더 부르면 된다.
     */
    @PostMapping("/snapshots-ranked")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public AdminRankingsSnapshotsRankedResponse startThumbnailRefresh(@RequestParam String platform) {
        return rankingThumbnailService.startRefresh(platform);
    }

    /**
     * 썸네일 파이프라인이 있는 플랫폼마다의 지금 상태(진행 중·끝남)와 처리한 개수. 목록이고 플랫폼 탭 순서다.
     * 화면은 한 번 불러 모든 플랫폼의 진행 상황을 받는다. 실행한 적이 없는 플랫폼은 state가 IDLE이다
     */
    @GetMapping("/snapshots-ranked")
    public List<AdminRankingsSnapshotsRankedResponse> getThumbnailRefreshStatuses() {
        return rankingThumbnailService.getRefreshStatuses();
    }
}
