// 서버 컴포넌트에서 피드 API를 부른다. 부르는 컴포넌트는 <Suspense> 안에 둔다(lib/api/server.ts 설명).

import { unstable_rethrow } from "next/navigation";
import { cache } from "react";
import { connection } from "next/server";
import { appendClusterParams } from "@/app/feed/_lib/clusterFilter";
import { FEED_NOT_OPEN, toPlatformLabels } from "@/app/feed/_lib/format";
import type {
  Cluster,
  Feed,
  FeedCursorPage,
  FeedKind,
  FeedPlatformInfo,
  PlatformLabels,
  UserCluster,
} from "@/app/feed/_lib/types";
import { serverFetch } from "@/lib/api/server";
import { ApiError } from "@/lib/api/types";
import { fetchAsViewer, fetchMine } from "@/lib/api/viewer";

/**
 * 피드 목록을 불러온 결과.
 * - ok: 피드와 다음 분량의 커서
 * - closed: 피드 점검 중(503 FEED_NOT_OPEN)
 * - failed: 그 밖의 실패
 */
export type FeedLoad =
  | { status: "ok"; feeds: Feed[]; nextCursor: string | null }
  | { status: "closed" }
  | { status: "failed" };

/**
 * 피드 목록 첫 분량. 로그인했으면 그 회원에게 맞춘 목록이다(fetchAsViewer).
 * clusterIds가 있으면 그 클러스터 중 하나라도 이어진 피드만 게시일 최신순이다(서버에서 거른다)
 */
export async function loadFeeds(kind: FeedKind, size: number, clusterIds: readonly number[] = []): Promise<FeedLoad> {
  try {
    const query = appendClusterParams(new URLSearchParams({ type: kind, size: String(size) }), clusterIds);
    const page = await fetchAsViewer<FeedCursorPage>(`/api/feeds?${query}`);
    return { status: "ok", feeds: page.content, nextCursor: page.nextCursor };
  } catch (error) {
    // Next 내부 오류(미리 그리기 중단 등)는 삼키지 않고 다시 던진다(#176)
    unstable_rethrow(error);
    return error instanceof ApiError && error.code === FEED_NOT_OPEN ? { status: "closed" } : { status: "failed" };
  }
}

/** 플랫폼 slug → 이름. 불러오지 못하면 빈 값이고, 그러면 화면에 slug를 그대로 보인다 */
export async function loadPlatformLabels(): Promise<PlatformLabels> {
  try {
    return toPlatformLabels(await serverFetch<FeedPlatformInfo[]>("/api/feeds/categories"));
  } catch (error) {
    unstable_rethrow(error);
    return {};
  }
}

/** 피드 화면 위에 보이는 클러스터 칩 수 */
export const KEYWORD_LIMIT = 10;

/**
 * 피드 화면 위의 클러스터 칩.
 * - mine: 로그인 회원의 내 클러스터(연관도 순)면 true. 비로그인이거나 내 클러스터가 없으면 공개 피드가 많은 공개 클러스터이고 false다
 * 불러오지 못하면 빈 목록이다. 제목 옆 개수와 칩이 같이 쓰므로 한 요청 안에서는 한 번만 부른다(cache)
 */
export const loadKeywords = cache(async (): Promise<{ clusters: Cluster[]; mine: boolean }> => {
  try {
    const [clusters, myClusters] = await Promise.all([
      fetchAsViewer<Cluster[]>("/api/feeds/clusters/preview"),
      fetchMine<UserCluster[]>("/api/feeds/clusters/me").catch(() => null),
    ]);
    return { clusters: clusters.slice(0, KEYWORD_LIMIT), mine: (myClusters?.length ?? 0) > 0 };
  } catch (error) {
    unstable_rethrow(error);
    return { clusters: [], mine: false };
  }
});

/** 상대 시각("2일 전")의 기준. 요청마다 새로 읽는다(Cache Components: 현재 시각을 읽기 전에 connection()) */
export async function requestTime(): Promise<number> {
  await connection();
  return Date.now();
}
