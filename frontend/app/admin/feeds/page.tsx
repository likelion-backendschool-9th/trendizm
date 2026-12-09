import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { adminLoadError } from "@/app/admin/components/AdminLoadError";
import AdminPage from "@/app/admin/components/AdminPage";
import {
  AdminFilters,
  AdminHeading,
  AdminNote,
  AdminSearch,
  AdminStack,
  AdminStats,
  AdminToolbar,
} from "@/app/admin/components/AdminParts";
import { formatCount } from "@/app/admin/_lib/format";
import ClusterTable from "@/app/admin/feeds/_components/ClusterTable";
import CollectPanel from "@/app/admin/feeds/_components/CollectPanel";
import styles from "@/app/admin/feeds/_components/Feeds.module.css";
import FeedTable from "@/app/admin/feeds/_components/FeedTable";
import {
  CLUSTER_PAGE_SIZE,
  clusterListQuery,
  FEEDS_PATH,
  FEED_PAGE_SIZE,
  feedListQuery,
  feedScreenHidden,
  feedScreenHref,
  MAX_CLUSTER_QUERY,
  MAX_FEED_QUERY,
  parseFeedScreenQuery,
  type FeedScreenQuery,
} from "@/app/admin/feeds/_lib/query";
import type { AdminCluster, AdminFeed, AdminFeedStats, FeedCollectProgress } from "@/app/admin/feeds/_lib/types";
import { serverFetch } from "@/lib/api/server";
import type { PageResponse } from "@/lib/api/types";

// 관리자 · 피드 리스트 관리 (admin/feeds). 탭·필터·검색·페이지는 주소에 둔다.

const TABS = [
  { slug: "feeds", label: "피드" },
  { slug: "clusters", label: "클러스터" },
  { slug: "collect", label: "수집" },
] as const;

const STATUSES = [
  { slug: "all", label: "전체" },
  { slug: "public", label: "공개" },
  { slug: "hidden", label: "숨김" },
] as const;

const FORMATS = [
  { slug: "", label: "전체" },
  { slug: "long", label: "롱폼" },
  { slug: "short", label: "숏폼" },
] as const;

const PLATFORMS = [
  { slug: "", label: "전체" },
  { slug: "youtube", label: "YouTube" },
  { slug: "instagram", label: "Instagram" },
  { slug: "tiktok", label: "TikTok" },
  { slug: "x", label: "X" },
] as const;

const SORTS = [
  { slug: "collected", label: "최근 수집순" },
  { slug: "published", label: "최근 게시순" },
] as const;

const OPENS = [
  { slug: "all", label: "전체" },
  { slug: "public", label: "공개" },
  { slug: "private", label: "비공개" },
] as const;

type Props = PageProps<"/admin/feeds">;

export const metadata: Metadata = {
  title: "피드 리스트 · 관리자",
};

export default function AdminFeedsPage({ searchParams }: Props) {
  return (
    <AdminPage
      title="피드 리스트 관리"
      current="피드 리스트 관리"
      description="피드를 찾아 숨기고, 클러스터를 공개하거나 비공개로 바꾸며, 수집 진행을 확인합니다."
    >
      <Suspense fallback={<p className="empty">불러오는 중...</p>}>
        <FeedsSection searchParams={searchParams} />
      </Suspense>
    </AdminPage>
  );
}

async function FeedsSection({ searchParams }: Pick<Props, "searchParams">) {
  const state = parseFeedScreenQuery(await searchParams);

  return (
    <>
      <nav aria-label="피드 관리" className={`tabs ${styles.tabs}`}>
        {TABS.map((tab) => (
          <Link
            key={tab.slug}
            href={feedScreenHref(state, { tab: tab.slug })}
            aria-current={tab.slug === state.tab ? "page" : undefined}
            className="tab"
          >
            {tab.label}
          </Link>
        ))}
      </nav>
      {state.tab === "clusters" ? (
        <ClusterSection state={state} />
      ) : state.tab === "collect" ? (
        <CollectSection />
      ) : (
        <FeedSection state={state} />
      )}
    </>
  );
}

async function FeedSection({ state }: { state: FeedScreenQuery }) {
  let stats: AdminFeedStats;
  let feeds: PageResponse<AdminFeed>;
  try {
    [stats, feeds] = await Promise.all([
      serverFetch<AdminFeedStats>("/api/admin/feeds/stats", { withAuth: true }),
      serverFetch<PageResponse<AdminFeed>>(`/api/admin/feeds?${feedListQuery(state)}`, { withAuth: true }),
    ]);
  } catch (error) {
    return adminLoadError(error, feedScreenHref(state, { status: "all", format: "", platform: "", q: "" }));
  }

  const filtered = state.status !== "all" || state.format !== "" || state.platform !== "" || state.q !== "";

  return (
    <AdminStack>
      <AdminHeading
        description={
          state.sort === "published"
            ? `최근 게시순이며 게시일이 없으면 맨 뒤입니다. 숨긴 피드도 포함합니다. ${FEED_PAGE_SIZE}개씩 보여요.`
            : `최근 수집순이며 숨긴 피드도 포함합니다. ${FEED_PAGE_SIZE}개씩 보여요.`
        }
      >
        피드 목록
      </AdminHeading>
      <AdminStats
        stats={[
          { label: "전체", value: formatCount(stats.total) },
          { label: "공개", value: formatCount(stats.visible) },
          { label: "숨김", value: formatCount(stats.hidden) },
        ]}
      />
      <AdminToolbar>
        <AdminFilters
          label="상태"
          filters={STATUSES.map((option) => ({
            label: option.label,
            href: feedScreenHref(state, { status: option.slug }),
            current: option.slug === state.status,
          }))}
        />
        <AdminFilters
          label="형식"
          filters={FORMATS.map((option) => ({
            label: option.label,
            href: feedScreenHref(state, { format: option.slug }),
            current: option.slug === state.format,
          }))}
        />
        <AdminFilters
          label="플랫폼"
          filters={PLATFORMS.map((option) => ({
            label: option.label,
            href: feedScreenHref(state, { platform: option.slug }),
            current: option.slug === state.platform,
          }))}
        />
        <AdminFilters
          label="정렬"
          filters={SORTS.map((option) => ({
            label: option.label,
            href: feedScreenHref(state, { sort: option.slug }),
            current: option.slug === state.sort,
          }))}
        />
        <AdminSearch
          placeholder="제목 또는 게시자"
          name="q"
          action={FEEDS_PATH}
          defaultValue={state.q}
          hidden={feedScreenHidden(state, ["q", "page"])}
          maxLength={MAX_FEED_QUERY}
        />
      </AdminToolbar>
      <FeedTable
        key={`${state.status}|${state.format}|${state.platform}|${state.sort}|${state.q}|${state.page}`}
        feeds={feeds}
        empty={
          <div className="empty">
            <p className="empty-title">
              {state.page > 0 && feeds.totalElements > 0 ? "이 페이지에는 피드가 없어요" : "조건에 맞는 피드가 없어요"}
            </p>
            {(state.page > 0 || filtered) && (
              <Link
                href={
                  state.page > 0
                    ? feedScreenHref(state, { page: 0 })
                    : feedScreenHref(state, { status: "all", format: "", platform: "", q: "" })
                }
                className="btn btn-secondary btn-sm"
              >
                {state.page > 0 ? "첫 페이지로" : "조건 지우기"}
              </Link>
            )}
          </div>
        }
      />
      <AdminNote>숨긴 피드는 회원 피드 목록에서 빠지고, 숨김을 해제하면 다시 나옵니다.</AdminNote>
    </AdminStack>
  );
}

async function ClusterSection({ state }: { state: FeedScreenQuery }) {
  let clusters: PageResponse<AdminCluster>;
  // 공개 클러스터 수(경고용). 필터가 "공개"이고 검색어가 없으면 본 목록과 같은 요청이라 다시 부르지 않는다(#246 리뷰)
  let publicCount: number;
  const sameAsPublicList = state.open === "public" && state.cq === "";
  try {
    const [list, publicList] = await Promise.all([
      serverFetch<PageResponse<AdminCluster>>(`/api/admin/feeds/clusters?${clusterListQuery(state)}`, {
        withAuth: true,
      }),
      sameAsPublicList
        ? null
        : serverFetch<PageResponse<AdminCluster>>("/api/admin/feeds/clusters?public=true&page=0", { withAuth: true }),
    ]);
    clusters = list;
    publicCount = (publicList ?? list).totalElements;
  } catch (error) {
    return adminLoadError(error, feedScreenHref(state, { open: "all", cq: "" }));
  }

  return (
    <AdminStack>
      <AdminHeading description={`한 페이지에 ${CLUSTER_PAGE_SIZE}개씩 보여요. 이 페이지에서 고르면 100개까지, '모두 고르기'로는 조건에 맞는 전체를 바꿀 수 있어요.`}>
        클러스터
      </AdminHeading>
      {publicCount === 0 && (
        <p role="alert" className={styles.warning}>
          공개 클러스터가 없어 회원 피드 목록이 점검 중으로 보입니다
        </p>
      )}
      <AdminToolbar>
        <AdminFilters
          label="공개 상태"
          filters={OPENS.map((option) => ({
            label: option.label,
            href: feedScreenHref(state, { open: option.slug }),
            current: option.slug === state.open,
          }))}
        />
        <AdminSearch
          placeholder="클러스터 이름"
          name="cq"
          action={FEEDS_PATH}
          defaultValue={state.cq}
          hidden={feedScreenHidden(state, ["cq", "cpage"])}
          maxLength={MAX_CLUSTER_QUERY}
        />
      </AdminToolbar>
      <ClusterTable
        key={`${state.open}|${state.cq}|${state.cpage}`}
        clusters={clusters}
        filter={{ open: state.open, query: state.cq }}
        empty={
          <div className="empty">
            <p className="empty-title">
              {state.cpage > 0 && clusters.totalElements > 0
                ? "이 페이지에는 클러스터가 없어요"
                : "조건에 맞는 클러스터가 없어요"}
            </p>
            {(state.cpage > 0 || state.open !== "all" || state.cq) && (
              <Link
                href={
                  state.cpage > 0
                    ? feedScreenHref(state, { cpage: 0 })
                    : feedScreenHref(state, { open: "all", cq: "" })
                }
                className="btn btn-secondary btn-sm"
              >
                {state.cpage > 0 ? "첫 페이지로" : "조건 지우기"}
              </Link>
            )}
          </div>
        }
      />
    </AdminStack>
  );
}

async function CollectSection() {
  let progress: FeedCollectProgress;
  try {
    progress = await serverFetch<FeedCollectProgress>("/api/admin/feeds/status", { withAuth: true });
  } catch (error) {
    return adminLoadError(error, feedScreenHref(parseFeedScreenQuery({}), { tab: "collect" }));
  }

  return <CollectPanel initial={progress} />;
}
