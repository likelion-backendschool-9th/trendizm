import type { Metadata } from "next";
import { Suspense } from "react";
import RatingListSection from "@/app/rating/_components/RatingListSection";
import RatingLoading from "@/app/rating/_components/RatingLoading";

export const metadata: Metadata = {
  title: "호·불호 평점",
};

// 전체 콘텐츠 목록. ?status=로 진행 상태, ?page=로 페이지를 고른다(1부터).
export default function RatingPage({ searchParams }: PageProps<"/rating">) {
  return (
    <Suspense fallback={<RatingLoading variant="list" />}>
      <RatingListSection searchParams={searchParams} />
    </Suspense>
  );
}
