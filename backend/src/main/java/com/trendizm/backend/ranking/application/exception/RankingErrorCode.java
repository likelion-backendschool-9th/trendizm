package com.trendizm.backend.ranking.application.exception;

import com.trendizm.backend.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 트렌드 순위 도메인 에러. 예: throw new BusinessException(RankingErrorCode.RANKING_PLATFORM_NOT_FOUND); */
public enum RankingErrorCode implements ErrorCode {

    /** Platform에 없는 slug. 예: platform=naver */
    RANKING_PLATFORM_NOT_FOUND(HttpStatus.NOT_FOUND, "플랫폼을 찾을 수 없습니다."),

    /** trend_ranking_categories에 없거나 조회 응답에서 빼는 미분류 카테고리 id */
    RANKING_CATEGORY_NOT_FOUND(HttpStatus.NOT_FOUND, "카테고리를 찾을 수 없습니다."),

    /** 카테고리 적용: 같은 플랫폼에 같은 slug의 카테고리가 생김(목록 안에서 겹치거나 미분류와 겹침). 메시지에 그 slug를 담는다 */
    RANKING_CATEGORY_SLUG_DUPLICATE(HttpStatus.CONFLICT, "이 플랫폼에 같은 주소 이름(slug)의 카테고리가 이미 있습니다."),

    /** 카테고리 적용: 같은 플랫폼에 같은 이름(title)의 카테고리가 생김. 메시지에 그 이름을 담는다 */
    RANKING_CATEGORY_TITLE_DUPLICATE(HttpStatus.CONFLICT, "이 플랫폼에 같은 이름의 카테고리가 이미 있습니다."),

    /** 카테고리 적용: 미분류는 목록에 넣을 수 없음(바꾸거나 지울 수 없다). 다른 카테고리의 slug를 uncategorized로 쓰는 것도 막는다 */
    RANKING_CATEGORY_LOCKED(HttpStatus.BAD_REQUEST, "미분류 카테고리는 바꾸거나 지울 수 없습니다."),

    /** 카테고리 적용: 목록에서 뺀(지울) 카테고리에 저장된 순위(trend_rankings)가 있음. 메시지에 그 이름을 담는다 */
    RANKING_CATEGORY_IN_USE(HttpStatus.CONFLICT, "저장된 순위가 있는 카테고리는 지울 수 없습니다."),

    /** 카테고리 적용: 같은 카테고리 id가 목록에 두 번 들어 있음 */
    RANKING_CATEGORY_LIST_INVALID(HttpStatus.BAD_REQUEST, "같은 카테고리가 목록에 두 번 들어 있습니다."),

    /** 순위 CSV 업로드: 문법·열·값이 틀린 줄이 있음. 줄마다 이유는 응답의 errors에 담는다 */
    RANKING_CSV_INVALID(HttpStatus.BAD_REQUEST, "CSV에 잘못된 줄이 있습니다. errors에서 줄 번호와 이유를 확인해 주세요."),

    /** 순위 CSV 업로드: 본문이 RankingCsvReader.MAX_BYTES(5MB)보다 큼 */
    RANKING_CSV_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE,"CSV가 너무 큽니다. 5MB 이하로 올려 주세요."),

    /** 서버의 순위 CSV 가져오기: 그 플랫폼의 수집 결과 폴더(ranking_{platform}_{YYYYMMDD}_{HHmmss})가 없음 */
    RANKING_SERVER_CSV_NOT_FOUND(HttpStatus.NOT_FOUND, "서버에 가져올 순위 CSV가 없습니다."),

    /**
     * 순위 CSV 업로드: 같은 플랫폼·카테고리·수집 시각의 스냅샷이 이미 있음 (같은 수집 결과를 다시 올림).
     * 새 수집분 저장: 같은 초에 두 번 저장해 수집 시각이 겹침
     */
    RANKING_SNAPSHOT_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 올린 수집 결과입니다."),

    /** 편집판 저장: 그 플랫폼·카테고리에 고칠 스냅샷이 없음(아직 수집 전). 새 수집분 저장(POST /new)을 쓴다 */
    RANKING_SNAPSHOT_NOT_FOUND(HttpStatus.NOT_FOUND, "고칠 순위가 없습니다. 아직 수집한 순위가 없으면 새 수집분으로 저장해 주세요."),

    /**
     * 편집판 저장: 화면을 불러온 뒤 순위가 바뀜. 새 수집분이 올라왔거나(collectedAt이 다름),
     * 보낸 순위·링크 id가 그 스냅샷의 1~10위에 없거나, 거의 동시에 다른 관리자가 저장함
     */
    RANKING_SNAPSHOT_CHANGED(HttpStatus.CONFLICT, "그사이 순위가 바뀌었습니다. 다시 불러온 뒤 고쳐 주세요."),

    /** 편집판 저장·새 수집분: 같은 순위나 링크 id가 두 번 있음, 새 수집분에 id를 넣음, 새 수집분에 순위가 없음. 메시지에 이유를 담는다 */
    RANKING_LIST_INVALID(HttpStatus.BAD_REQUEST, "같은 순위나 링크가 목록에 두 번 들어 있습니다."),

    /** 편집판 저장·새 수집분: 대소문자를 무시하고 같은 키워드가 두 순위에 있음. 메시지에 두 순위와 키워드를 담는다 */
    RANKING_KEYWORD_DUPLICATE(HttpStatus.CONFLICT, "같은 키워드가 두 순위에 있습니다."),

    /** 링크 고치기·썸네일 올리기: trend_ranking_links에 없는 id */
    RANKING_LINK_NOT_FOUND(HttpStatus.NOT_FOUND, "링크를 찾을 수 없습니다."),

    /** 편집판 저장·새 수집분·링크 고치기: 한 순위에 같은 주소의 링크가 두 개 생김. 메시지에 순위와 주소를 담는다 */
    RANKING_LINK_DUPLICATE(HttpStatus.CONFLICT, "이 순위에 같은 주소의 링크가 이미 있습니다."),

    /**
     * 편집판 저장·새 수집분에 미분류를 넣음. 미분류는 수집한 키워드와 링크를 그대로 두고, 링크의 제목·주소(PATCH)와
     * 썸네일(올리기·지우기)만 고친다(관리자 화면의 미분류 보기). 키워드·링크를 빼거나 더하는 것은 막는다
     */
    RANKING_UNCATEGORIZED_LOCKED(HttpStatus.BAD_REQUEST, "미분류는 링크의 제목·주소·썸네일만 고칠 수 있습니다."),

    /** 썸네일 올리기: Content-Type과 파일 앞부분이 허용한 이미지 형식(global.web.ImageType)이 아님 */
    RANKING_THUMBNAIL_INVALID(HttpStatus.BAD_REQUEST, "jpg·png·webp·gif 이미지만 썸네일로 올릴 수 있습니다."),

    /** 썸네일 올리기: RankingThumbnailServiceImpl.MAX_UPLOAD_BYTES(5MB)보다 큼 */
    RANKING_THUMBNAIL_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "썸네일 이미지가 너무 큽니다. 5MB 이하로 올려 주세요."),

    /** 순위 링크 썸네일 갱신: 그 플랫폼의 작업이 이미 실행 중이라 새로 시작하지 않음 (다른 플랫폼은 따로 돈다) */
    RANKING_THUMBNAIL_REFRESH_RUNNING(HttpStatus.CONFLICT, "이 플랫폼의 썸네일 갱신이 이미 진행 중입니다. 상태를 조회해 주세요."),

    /** 순위 링크 썸네일 갱신: 썸네일 파이프라인(Platform.getSnapshotPipeline())이 없는 플랫폼. 예: platform=threads */
    RANKING_THUMBNAIL_PIPELINE_UNSUPPORTED(HttpStatus.BAD_REQUEST, "썸네일을 가져올 수 없는 플랫폼입니다.");

    private final HttpStatus status;
    private final String message;

    RankingErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }
}
