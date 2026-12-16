// 트렌드 피드 API의 응답 모양. 백엔드 feed.application.dto와 맞춘다.

/** 롱폼·숏폼. 피드 목록의 type 파라미터(GET /api/feeds?type=long|short)와 같다 */
export type FeedKind = "long" | "short";

/** 피드 하나(FeedResponse) */
export type Feed = {
  id: number;
  /** 플랫폼 slug(youtube, instagram, x, tiktok). 이름은 플랫폼 목록(GET /api/feeds/categories)의 label로 바꾼다 */
  platform: string;
  externalId: string;
  format: "LONG" | "SHORT";
  title: string;
  profileName: string | null;
  /** img src에 그대로 쓰는 주소(/images/feeds/...). 썸네일이 없으면 null */
  thumbnailUrl: string | null;
  /** 원래 게시물 주소. 피드를 누르면 새 탭으로 연다 */
  sourceUrl: string;
  durationSeconds: number | null;
  viewCount: number | null;
  /** 게시 시각. 한국 시각이고 시간대 표시가 없다. 예: "2026-12-01T12:00:00" */
  publishedAt: string | null;
};

/**
 * 피드 목록 한 번 분량(FeedsResponse). 다음 분량은 nextCursor를 cursor로 넘겨 받고, null이면 더 없다.
 * 커서는 그대로 돌려주기만 한다(형식이 바뀔 수 있어 화면에서 읽거나 만들지 않는다)
 */
export type FeedCursorPage = { content: Feed[]; nextCursor: string | null };

/** 피드 플랫폼 하나(FeedsCategoriesResponse). 예: { slug: "youtube", label: "YouTube" } */
export type FeedPlatformInfo = { slug: string; label: string };

/** 플랫폼 slug → 화면에 보일 이름 */
export type PlatformLabels = Record<string, string>;

/** 알고리즘 클러스터 하나(FeedsClustersResponse) */
export type Cluster = { id: number; name: string; isPublic: boolean };

/**
 * 피드 화면 위의 클러스터 칩 하나(FeedsClustersPreviewResponse).
 * mine은 로그인 회원이면 true(내 클러스터)나 false(남는 자리를 채운 인기 클러스터)이고, 비로그인이면 null이다
 */
export type PreviewCluster = Cluster & { mine: boolean | null };

/** 내 클러스터 하나(FeedsClustersMeResponse). relevance는 연관도(1~100, 클수록 우선) */
export type UserCluster = { id: number; name: string; relevance: number };

/** 화면에 그릴 모양으로 바꾼 피드 한 칸(format.ts의 toFeedVideo) */
export type FeedVideo = {
  id: number;
  title: string;
  /** 플랫폼 slug. 홈 화면이 플랫폼 색 점을 고르는 데 쓴다 */
  platformSlug: string;
  /** 플랫폼 이름 */
  platform: string;
  /** 08:24, 1:02:03. 길이를 모르면 null */
  duration: string | null;
  channel: string | null;
  /** 조회 12.4만. 조회 수를 모르면 null */
  views: string | null;
  /** 2일 전. 게시 시각을 모르면 null */
  publishedAgo: string | null;
  thumbnailUrl: string | null;
  /** 누르면 새 탭으로 여는 원래 게시물 주소. http·https 주소가 아니면 null이고 링크를 걸지 않는다 */
  sourceUrl: string | null;
};
