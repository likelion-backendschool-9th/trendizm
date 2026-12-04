import type { RankingTabs } from "@/app/ranking/_lib/types";
import { serverFetch } from "@/lib/api/server";
import { ApiError } from "@/lib/api/types";

/**
 * 그 플랫폼의 탭(GET /api/rankings/tabs?platform=). 플랫폼은 늘 전체이고, 카테고리는 이 플랫폼의 것이다(없으면 빈 목록).
 * 없는 플랫폼이면 null이다. 화면은 404를 보여 준다.
 * 서버 컴포넌트(/ranking/[platform], /ranking/[platform]/[category])에서만 부른다.
 */
export async function fetchTabs(platform: string): Promise<RankingTabs | null> {
  const query = new URLSearchParams({ platform });
  try {
    return await serverFetch<RankingTabs>(`/api/rankings/tabs?${query}`);
  } catch (error) {
    if (error instanceof ApiError && error.code === "RANKING_PLATFORM_NOT_FOUND") {
      return null;
    }
    throw error;
  }
}
