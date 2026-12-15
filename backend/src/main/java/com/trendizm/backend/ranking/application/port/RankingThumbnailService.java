package com.trendizm.backend.ranking.application.port;

import com.trendizm.backend.ranking.application.dto.AdminRankingsLinkThumbnailResponse;
import com.trendizm.backend.ranking.application.dto.AdminRankingsSnapshotsRankedResponse;
import java.util.List;

/** 순위 관련 링크의 썸네일 (관리자). 작업은 플랫폼마다 따로 돈다 */
public interface RankingThumbnailService {

    /**
     * 그 플랫폼의 화면에 나오는 링크(카테고리별 최신 스냅샷 1~10위의 링크 전부, GET /api/rankings와 같은 범위)의 썸네일을
     * 새로 찾아 덮어쓰는 작업을 백그라운드에서 시작하고, 시작 직후 상태를 준다. platform은 slug다(예: instagram).
     * 찾지 못한 링크는 썸네일을 그대로 둔다. 다른 플랫폼의 작업이 돌고 있어도 시작한다.
     * - 없는 slug면 RANKING_PLATFORM_NOT_FOUND(404)
     * - 썸네일 파이프라인(Platform.getSnapshotPipeline())이 없는 플랫폼이면 RANKING_THUMBNAIL_PIPELINE_UNSUPPORTED(400). 지금은 youtube·instagram·tiktok만 된다
     * - 그 플랫폼의 작업이 이미 실행 중이면 RANKING_THUMBNAIL_REFRESH_RUNNING(409)
     */
    AdminRankingsSnapshotsRankedResponse startRefresh(String platform);

    /**
     * 썸네일 파이프라인이 있는 플랫폼마다의 지금 상태(플랫폼 선언 순서). 서버를 켠 뒤 그 플랫폼을 실행한 적이 없으면 state가 IDLE이다
     */
    List<AdminRankingsSnapshotsRankedResponse> getRefreshStatuses();

    /**
     * 관리자가 고른 이미지 파일을 링크 하나의 썸네일로 저장한다. contentType은 요청의 Content-Type이고, content는 파일 내용 그대로다.
     * 파일은 썸네일 받아오기와 같은 폴더(업로드 이미지 폴더의 thumbs)에 올릴 때마다 새 이름으로 저장한다(RankingThumbnailFilename.uploaded).
     * 썸네일 받아오기는 파일이 있는 링크를 건너뛰므로, 올린 썸네일은 다시 받아와도 그대로다. 바뀐 링크를 준다.
     * - 5MB보다 크면 RANKING_THUMBNAIL_TOO_LARGE, Content-Type과 파일 앞부분이 jpg·png·webp·gif가 아니면 RANKING_THUMBNAIL_INVALID
     * - 없는 링크면 RANKING_LINK_NOT_FOUND
     */
    AdminRankingsLinkThumbnailResponse uploadThumbnail(Long linkId, String contentType, byte[] content);

    /**
     * 링크 하나의 썸네일을 지운다(썸네일 없음). thumbnail이 저장한 파일명이면(RankingThumbnailFilename.isStoredFilename)
     * thumbs 폴더의 그 파일도 지운다. 예전 CDN 주소면 값만 지운다. 썸네일이 없으면 그대로 둔다. 바뀐 링크를 준다.
     * 썸네일 받아오기는 파일이 없는 링크를 다시 받으므로, Instagram 링크는 다음 받아오기 때 다시 생길 수 있다.
     * - 없는 링크면 RANKING_LINK_NOT_FOUND
     */
    AdminRankingsLinkThumbnailResponse deleteThumbnail(Long linkId);
}
