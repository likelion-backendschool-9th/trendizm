import { firstParam } from "@/app/admin/_lib/params";
import { toApiPage } from "@/lib/api/types";

export const FEEDS_PATH = "/admin/feeds";
export const FEED_PAGE_SIZE = 20;
/** 클러스터 목록은 백엔드가 50개씩 준다 */
export const CLUSTER_PAGE_SIZE = 50;
export const MAX_FEED_QUERY = 100;
export const MAX_CLUSTER_QUERY = 50;
/** 클러스터 공개·비공개 API가 한 번에 받는 개수 */
export const MAX_CLUSTER_SELECTION = 100;

const TABS = ["feeds", "clusters", "collect"] as const;
const STATUSES = ["all", "public", "hidden"] as const;
const FORMATS = ["", "long", "short"] as const;
const PLATFORMS = ["", "youtube", "instagram", "tiktok", "x"] as const;
const OPENS = ["all", "public", "private"] as const;
const SORTS = ["collected", "published"] as const;

export type FeedTab = (typeof TABS)[number];
export type FeedStatusFilter = (typeof STATUSES)[number];
export type FeedFormatFilter = (typeof FORMATS)[number];
export type FeedPlatformFilter = (typeof PLATFORMS)[number];
export type ClusterOpenFilter = (typeof OPENS)[number];
export type FeedSort = (typeof SORTS)[number];

/** 주소에 둔 화면 조건. page·cpage는 API 기준(0부터) */
export type FeedScreenQuery = {
  tab: FeedTab;
  status: FeedStatusFilter;
  format: FeedFormatFilter;
  platform: FeedPlatformFilter;
  sort: FeedSort;
  q: string;
  page: number;
  open: ClusterOpenFilter;
  cq: string;
  cpage: number;
};

type RawParams = {
  tab?: string | string[];
  status?: string | string[];
  format?: string | string[];
  platform?: string | string[];
  sort?: string | string[];
  q?: string | string[];
  page?: string | string[];
  open?: string | string[];
  cq?: string | string[];
  cpage?: string | string[];
};

function oneOf<T extends string>(value: string | undefined, allowed: readonly T[], fallback: T): T {
  return (allowed as readonly string[]).includes(value ?? "") ? (value as T) : fallback;
}

/** 주소의 탭·필터·검색·페이지. 허용하지 않는 값은 기본값으로 본다 */
export function parseFeedScreenQuery(params: RawParams): FeedScreenQuery {
  return {
    tab: oneOf(firstParam(params.tab), TABS, "feeds"),
    status: oneOf(firstParam(params.status), STATUSES, "all"),
    format: oneOf(firstParam(params.format), FORMATS, ""),
    platform: oneOf(firstParam(params.platform), PLATFORMS, ""),
    sort: oneOf(firstParam(params.sort), SORTS, "collected"),
    q: (firstParam(params.q) ?? "").trim().slice(0, MAX_FEED_QUERY),
    page: toApiPage(firstParam(params.page)),
    open: oneOf(firstParam(params.open), OPENS, "all"),
    cq: (firstParam(params.cq) ?? "").trim().slice(0, MAX_CLUSTER_QUERY),
    cpage: toApiPage(firstParam(params.cpage)),
  };
}

/**
 * 조건을 주소로 만든다. 기본값(전체, 첫 페이지, 빈 검색)은 빼서 주소를 짧게 둔다.
 * 피드 필터·검색·정렬을 바꾸면 피드 페이지를, 클러스터 필터·검색을 바꾸면 클러스터 페이지를 처음으로 돌린다.
 */
export function feedScreenHref(current: FeedScreenQuery, patch: Partial<FeedScreenQuery> = {}): string {
  const next: FeedScreenQuery = { ...current, ...patch };
  if ("status" in patch || "format" in patch || "platform" in patch || "q" in patch || "sort" in patch) {
    next.page = 0;
  }
  if ("open" in patch || "cq" in patch) {
    next.cpage = 0;
  }
  const params = new URLSearchParams();
  params.set("tab", next.tab);
  if (next.status !== "all") params.set("status", next.status);
  if (next.format) params.set("format", next.format);
  if (next.platform) params.set("platform", next.platform);
  if (next.sort !== "collected") params.set("sort", next.sort);
  if (next.q) params.set("q", next.q);
  if (next.page > 0) params.set("page", String(next.page + 1));
  if (next.open !== "all") params.set("open", next.open);
  if (next.cq) params.set("cq", next.cq);
  if (next.cpage > 0) params.set("cpage", String(next.cpage + 1));
  return `${FEEDS_PATH}?${params}`;
}

/** 검색창이 다시 제출할 때 유지할 숨은 값. omit에 넣은 이름은 뺀다(입력칸·페이지 초기화) */
export function feedScreenHidden(current: FeedScreenQuery, omit: string[]): Record<string, string> {
  const query = feedScreenHref(current).split("?")[1] ?? "";
  const params = new URLSearchParams(query);
  for (const key of omit) params.delete(key);
  return Object.fromEntries(params.entries());
}

/** 피드 목록 API 쿼리 */
export function feedListQuery(state: FeedScreenQuery): string {
  const params = new URLSearchParams({
    status: state.status,
    page: String(state.page),
    size: String(FEED_PAGE_SIZE),
  });
  if (state.format) params.set("format", state.format);
  if (state.platform) params.set("platform", state.platform);
  // 화면 주소(feedScreenHref)와 같은 기준: 기본값이 아니면 넘긴다
  if (state.sort !== "collected") params.set("sort", state.sort);
  if (state.q) params.set("q", state.q);
  return params.toString();
}

/** 클러스터 목록 API 쿼리. open은 백엔드의 public(true·false)로 바꾼다 */
export function clusterListQuery(state: FeedScreenQuery): string {
  const params = new URLSearchParams({ page: String(state.cpage) });
  if (state.open === "public") params.set("public", "true");
  if (state.open === "private") params.set("public", "false");
  if (state.cq) params.set("query", state.cq);
  return params.toString();
}
