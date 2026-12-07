import { notFound, unstable_rethrow } from "next/navigation";
import RatingDetail from "@/app/rating/_components/RatingDetail";
import type { RatingAudience, RatingContentDetail, RatingReviewItem, Sentiment } from "@/app/rating/_lib/types";
import RefreshAfterReissue from "@/components/RefreshAfterReissue";
import { serverFetch } from "@/lib/api/server";
import { ApiError, type PageResponse } from "@/lib/api/types";
import { fetchAsViewer, fetchMine, renderedAsGuest } from "@/lib/api/viewer";

export const REVIEW_PAGE_SIZE = 10;

type RatingDetailSectionProps = {
  params: Promise<{ id: string }>;
  sentiment: Sentiment;
};

// 콘텐츠 상세와, 고른 쪽(좋아요·싫어요) 후기 첫 페이지(최신순), 로그인했으면 내 후기를 불러온다.
// 내 후기는 목록 첫 페이지에 없거나 다른 탭(호/불호)에 있어도 "내 후기 수정" 폼을 채우려고 따로 받는다.
// /rating/[id]/like와 /rating/[id]/dislike가 <Suspense> 안에서 같이 쓴다.
// 없거나 숨긴 콘텐츠면 백엔드가 404를 주므로 404 화면을 보여 준다.
export default async function RatingDetailSection({ params, sentiment }: RatingDetailSectionProps) {
  const { id } = await params;
  if (!/^\d+$/.test(id)) {
    notFound();
  }

  let content: RatingContentDetail;
  try {
    content = await serverFetch<RatingContentDetail>(`/api/ratings/${id}`);
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      notFound();
    }
    throw error;
  }

  const [reviews, asGuest, myReview, audience] = await Promise.all([
    fetchAsViewer<PageResponse<RatingReviewItem>>(
      `/api/ratings/${id}/reviews?sentiment=${sentiment}&sort=latest&page=0&size=${REVIEW_PAGE_SIZE}`,
    ),
    renderedAsGuest(),
    fetchMine<RatingReviewItem>(`/api/ratings/${id}/reviews/me`),
    // 공통 특성은 부가 정보라, 받지 못해도 상세 화면은 그대로 보여 준다.
    // 미리 그리기 중단·redirect 같은 Next 내부 신호는 삼키지 않고 다시 던진다(HomeRatings와 같다)
    serverFetch<RatingAudience>(`/api/ratings/${id}/audience?sentiment=${sentiment}`).catch((error) => {
      unstable_rethrow(error);
      return null;
    }),
  ]);

  return (
    <>
      {/* 액세스 토큰 없이 그렸으면, 브라우저에서 로그인을 확인(필요하면 재발급)한 뒤 로그인 상태면 다시 그린다 */}
      {asGuest && <RefreshAfterReissue />}
      <RatingDetail
        content={content}
        sentiment={sentiment}
        reviews={reviews}
        myReview={myReview}
        asGuest={asGuest}
        audience={audience}
      />
    </>
  );
}
