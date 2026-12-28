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

/** 수집 단계. 이 순서대로 진행한다 */
export type FeedCollectStage = "SELECT" | "METADATA" | "ANALYZE" | "SAVE";

/** 단계의 시작·끝 시각. 진행 중이면 finishedAt이 null */
export type FeedCollectStageTime = {
  stage: FeedCollectStage;
  startedAt: string;
  finishedAt: string | null;
};

/** 파이프라인 로그 한 줄. text는 Python이 낸 문구 그대로다. 화면에서도 고치지 않는다 */
export type FeedCollectLogLine = {
  stage: FeedCollectStage;
  at: string;
  text: string;
};

/** 파이프라인이 영상을 처리하지 못한 이유와 그 수. reason은 Python이 낸 문구 그대로다 */
export type FeedCollectErrorReason = {
  stage: FeedCollectStage;
  reason: string;
  count: number;
};

/** 저장하지 못한 수집 결과 한 줄 */
export type FeedCollectFailure = {
  line: number;
  platform: string;
  externalId: string;
  reason: string;
};

/**
 * 수집 작업 상태. 백엔드 AdminFeedsStatusResponse 중 화면에 쓰는 값이다.
 * - readyCount: 영상 정보를 받아 분석할 영상 수. analyzedCount는 정보를 받지 못한 영상(targetCount - readyCount)도 센다
 * - pipelineErrorReasons: 처리하지 못한 이유별 수. 많은 순으로 일부만 오고, 수는 pipelineErrorCount가 모두 센다
 * - failed: 저장하지 못한 줄. 최대 100개이고, 수는 failedCount가 모두 센다
 */
export type FeedCollectProgress = {
  state: FeedCollectState;
  startedAt: string | null;
  finishedAt: string | null;
  linkCount: number;
  targetCount: number;
  targetPlatforms: { platform: string; count: number }[];
  readyCount: number;
  analyzedCount: number;
  pipelineErrorCount: number;
  pipelineErrorReasons: FeedCollectErrorReason[];
  rowCount: number;
  createdCount: number;
  skippedCount: number;
  failedCount: number;
  clusterCreatedCount: number;
  message: string | null;
  failed: FeedCollectFailure[];
  /** 지금까지 시작한 단계 */
  stages: FeedCollectStageTime[];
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
