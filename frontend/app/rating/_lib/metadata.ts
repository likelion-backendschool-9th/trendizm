import { unstable_rethrow } from "next/navigation";
import type { RatingContentDetail } from "@/app/rating/_lib/types";
import { serverFetch } from "@/lib/api/server";

/**
 * 콘텐츠 상세(좋아요·싫어요 탭)의 브라우저 탭 제목(#232). 예: "여름의 끝에서 · 호·불호 평점"
 * 콘텐츠 상세 조회(GET /api/ratings/{id})는 조회수 같은 부수 효과가 없어서 화면과 따로 한 번 더 불러도 된다.
 * 없거나 숨긴 콘텐츠, 받지 못한 경우는 "호·불호 평점"으로 둔다(화면이 404를 따로 보여 준다).
 */
export async function ratingContentTitle(id: string): Promise<string> {
  if (!/^\d+$/.test(id)) {
    return "호·불호 평점";
  }
  try {
    const content = await serverFetch<RatingContentDetail>(`/api/ratings/${id}`);
    return `${content.title} · 호·불호 평점`;
  } catch (error) {
    // Next가 렌더링을 미루려고 던지는 신호는 삼키지 않고 다시 던진다
    unstable_rethrow(error);
    return "호·불호 평점";
  }
}
