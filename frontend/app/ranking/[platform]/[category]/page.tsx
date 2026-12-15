import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import RankingList from "@/app/ranking/_components/RankingList";
import RankingSkeleton from "@/app/ranking/_components/RankingSkeleton";
import { fetchTabs } from "@/app/ranking/_lib/tabs";
import type { RankingSnapshot } from "@/app/ranking/_lib/types";
import { serverFetch } from "@/lib/api/server";
import { ApiError } from "@/lib/api/types";

export async function generateMetadata({ params }: PageProps<"/ranking/[platform]/[category]">): Promise<Metadata> {
  const { platform, category } = await params;
  const tabs = await fetchTabs(platform);
  const label = tabs?.platforms.find((item) => item.slug === platform)?.label;
  const categoryTitle = tabs?.categories.find((item) => item.slug === category)?.title;
  if (!label) return { title: "플랫폼별 트렌드 순위" };
  return { title: categoryTitle ? `${categoryTitle} · ${label} · 플랫폼별 트렌드 순위` : `${label} · 플랫폼별 트렌드 순위` };
}

// 플랫폼·카테고리의 가장 최근 순위. 예: /ranking/instagram/challenge
// 주소의 두 slug를 그대로 순위 API(GET /api/rankings?platform=instagram&category=challenge)에 보낸다.
// 탭 목록(그 플랫폼의 카테고리, GET /api/rankings/tabs?platform=)과 순위는 서로 기다릴 필요가 없어 함께 부른다.
// 카테고리는 플랫폼마다 따로라서, 그 플랫폼에 없는 카테고리 slug면 순위 API가 404를 준다.
export default function RankingCategoryPage({
  params,
}: PageProps<"/ranking/[platform]/[category]">) {
  return (
    <Suspense fallback={<RankingSkeleton />}>
      <RankingCategory params={params} />
    </Suspense>
  );
}

async function RankingCategory({
  params,
}: Pick<PageProps<"/ranking/[platform]/[category]">, "params">) {
  const { platform, category } = await params;
  const [tabs, snapshot] = await Promise.all([fetchTabs(platform), fetchSnapshot(platform, category)]);
  if (!tabs) {
    notFound();
  }

  return (
    <RankingList
      tabs={tabs}
      platform={platform}
      category={category}
      rankings={snapshot.rankings}
      collectedAt={snapshot.collectedAt}
    />
  );
}

// 없는 플랫폼·카테고리(미분류 포함)는 백엔드가 404로 알려 주므로 404 화면을 보여 준다.
async function fetchSnapshot(platform: string, category: string): Promise<RankingSnapshot> {
  const query = new URLSearchParams({ platform, category });
  try {
    return await serverFetch<RankingSnapshot>(`/api/rankings?${query}`);
  } catch (error) {
    if (
      error instanceof ApiError &&
      (error.code === "RANKING_PLATFORM_NOT_FOUND" || error.code === "RANKING_CATEGORY_NOT_FOUND")
    ) {
      notFound();
    }
    throw error;
  }
}
