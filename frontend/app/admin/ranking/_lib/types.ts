// 순위 관리 API(/api/admin/rankings) 응답 형식. 백엔드 ranking 도메인의 application/dto와 같다.
// 조회 응답(RankingTabs, RankingSnapshot)은 app/ranking/_lib/types.ts에 있다. 관리자 조회도 같은 형식이다.

/**
 * 미분류 카테고리의 slug(백엔드 TrendRankingCategory.UNCATEGORIZED_SLUG).
 * 관리자 탭(GET /api/admin/rankings/tabs)에만 맨 뒤에 들어 있고, 고르면 편집판 대신 미분류 보기(RankingUncategorized)를 보인다
 */
export const UNCATEGORIZED_SLUG = "uncategorized";

/** 새로 만드는 미분류 카테고리의 이름(백엔드 TrendRankingCategory.UNCATEGORIZED_TITLE). 수집 CSV의 category 값과 같다 */
export const UNCATEGORIZED_TITLE = "미분류";

/** POST /api/admin/rankings (CSV 업로드) 결과 */
export type RankingImportResult = {
  /** 올린 수집 결과의 수집 시각. 예: "2026-12-01T11:43:00" */
  collectedAt: string;
  savedRankingCount: number;
  savedLinkCount: number;
  /** 저장하지 않은 줄(DB에 없는 카테고리, 순위가 빈 줄) */
  skipped: { line: number; category: string; keyword: string; reason: string }[];
  /** 같은 카테고리에서 하나로 합친 키워드. lines의 첫 줄이 남긴 줄이다 */
  merged: { category: string; keyword: string; lines: number[] }[];
};

/** GET /api/admin/rankings/server?platform= (서버에 남은 가장 최근 수집 결과 CSV. 저장하지 않은 원본) */
export type RankingServerCsv = {
  /** 수집 결과 폴더 이름. 예: "ranking_instagram_20261201_111323" */
  folder: string;
  /** CSV 파일 이름. 예: "ranking_instagram.csv" */
  filename: string;
  /** 파일 내용(UTF-8) */
  csv: string;
};

/** 썸네일 갱신 작업의 상태. 서버 메모리에만 있어서 서버를 다시 켜면 IDLE이다 */
export type ThumbnailRefreshState = "IDLE" | "RUNNING" | "COMPLETED" | "STOPPED" | "FAILED";

/** POST /api/admin/rankings/snapshots-ranked?platform= 의 응답, GET은 이것의 목록(파이프라인이 있는 플랫폼마다 하나) */
export type RankingThumbnailStatus = {
  state: ThumbnailRefreshState;
  /** 이 상태의 플랫폼 slug. 작업은 플랫폼마다 따로 돈다 */
  platform: string;
  startedAt: string | null;
  finishedAt: string | null;
  /** 그 플랫폼의 화면에 나오는 링크(카테고리별 최신 1~10위) 수 */
  targetCount: number;
  /** updatedCount + skippedCount + failedCount */
  processedCount: number;
  /** 새 썸네일 파일을 저장한 링크 수 */
  updatedCount: number;
  /** 이미 파일이 있어 건너뛴 링크 수 */
  skippedCount: number;
  failedCount: number;
  /** 진행 중이면 지금 단계, 멈췄으면 이유. 없으면 null */
  message: string | null;
  /** 썸네일을 찾지 못한 링크. 이 링크들의 썸네일은 바뀌지 않았다 */
  failed: { linkId: number; platform: string; url: string }[];
};
