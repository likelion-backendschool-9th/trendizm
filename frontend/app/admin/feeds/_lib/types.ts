// 관리자 피드 화면이 받는 백엔드 응답. 이름은 피드 관리자 API의 기록 필드와 같다.

/** 피드에 붙은 클러스터. 연관도가 높은 순으로 최대 5개 */
export type AdminFeedCluster = {
  name: string;
  relevance: number;
  isPublic: boolean;
};

/** 관리자 피드 목록의 한 줄. 숨긴 피드도 온다 */
export type AdminFeed = {
  id: number;
  platform: string;
  externalId: string;
  format: string;
  title: string;
  profileName: string | null;
  thumbnailUrl: string | null;
  sourceUrl: string;
  viewCount: number | null;
  durationSeconds: number | null;
  publishedAt: string | null;
  hidden: boolean;
  clusters: AdminFeedCluster[];
};

/** 전체·공개·숨김 피드 수. visible은 공개 */
export type AdminFeedStats = {
  total: number;
  visible: number;
  hidden: number;
};

/** 클러스터 목록의 한 줄. feedCount는 숨기지 않은 피드 수 */
export type AdminCluster = {
  id: number;
  name: string;
  isPublic: boolean;
  feedCount: number;
};

export type FeedCollectState = "IDLE" | "RUNNING" | "COMPLETED" | "STOPPED" | "FAILED";

/** 저장하지 못한 수집 결과 한 줄 */
export type FeedCollectFailure = {
  line: number;
  platform: string;
  externalId: string;
  reason: string;
};

/** 수집 작업 상태. 실패한 줄(failed)은 최대 100개이고, 수는 failedCount가 모두 센다 */
export type FeedCollectProgress = {
  state: FeedCollectState;
  startedAt: string | null;
  finishedAt: string | null;
  linkCount: number;
  targetCount: number;
  analyzedCount: number;
  createdCount: number;
  skippedCount: number;
  failedCount: number;
  clusterCreatedCount: number;
  message: string | null;
  failed: FeedCollectFailure[];
};

/** 썸네일 폴더에서 피드에 연결되지 않은 파일 */
export type ThumbnailOrphans = {
  fileCount: number;
  orphanCount: number;
  files: string[];
};

/** 썸네일 정리 결과 */
export type ThumbnailCleanup = {
  deletedCount: number;
  deleted: string[];
  failed: string[];
};
