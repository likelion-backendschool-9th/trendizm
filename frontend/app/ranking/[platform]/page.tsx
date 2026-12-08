import type { Metadata } from "next";
import { notFound, redirect } from "next/navigation";
import { Suspense } from "react";
import RankingList from "@/app/ranking/_components/RankingList";
import RankingSkeleton from "@/app/ranking/_components/RankingSkeleton";
import { fetchTabs } from "@/app/ranking/_lib/tabs";

export async function generateMetadata({ params }: PageProps<"/ranking/[platform]">): Promise<Metadata> {
  const { platform } = await params;
  const tabs = await fetchTabs(platform);
  const label = tabs?.platforms.find((item) => item.slug === platform)?.label;
  return { title: label ? `${label} · 플랫폼별 트렌드 순위` : "플랫폼별 트렌드 순위" };
}

// 플랫폼만 고른 주소는 그 플랫폼의 첫 번째 카테고리로 보낸다. 예: /ranking/instagram → /ranking/instagram/challenge
// 카테고리는 플랫폼마다 따로 있다(GET /api/rankings/tabs?platform=). 그 플랫폼에 카테고리가 하나도 없으면
// 다른 플랫폼의 카테고리로 넘어가지 않고, 탭과 '카테고리가 없습니다' 화면을 보여 준다.
export default function RankingPlatformPage(
  { params } : PageProps<"/ranking/[platform]">
) {
  return (
    <Suspense fallback={<RankingSkeleton />}>
      <RankingPlatform params={params} />
    </Suspense>
  );
}

async function RankingPlatform({
  params,
}: Pick<PageProps<"/ranking/[platform]">, "params">) {
  const { platform } = await params;
  const tabs = await fetchTabs(platform);
  if (!tabs) {
    notFound();
  }

  const [category] = tabs.categories;
  if (category) {
    redirect(`/ranking/${platform}/${category.slug}`);
  }

  return <RankingList tabs={tabs} platform={platform} rankings={[]} />;
}
