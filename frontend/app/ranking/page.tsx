import type { Metadata } from "next";
import { redirect } from "next/navigation";
import { Suspense } from "react";
import RankingSkeleton from "@/app/ranking/_components/RankingSkeleton";
import type { RankingTabs } from "@/app/ranking/_lib/types";
import { serverFetch } from "@/lib/api/server";

export const metadata: Metadata = {
  title: "플랫폼별 트렌드 순위",
};

// /ranking은 첫 번째 플랫폼 주소로 보낸다. 플랫폼은 백엔드(GET /api/rankings/tabs)에서 받는다.
// 카테고리는 플랫폼마다 따로 있어서, 첫 카테고리로 보내는 일은 플랫폼 주소(/ranking/[platform])가 한다.
export default function RankingPage() {
  return (
    <Suspense fallback={<RankingSkeleton />}>
      <RedirectToFirstPlatform />
    </Suspense>
  );
}

// 항상 redirect하므로 그리는 것이 없다(redirect는 예외를 던져 돌아오지 않는다)
async function RedirectToFirstPlatform(): Promise<never> {
  const { platforms } = await serverFetch<RankingTabs>("/api/rankings/tabs");
  const [platform] = platforms;

  redirect(`/ranking/${platform.slug}`);
}
