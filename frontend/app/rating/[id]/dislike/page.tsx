import type { Metadata } from "next";
import { Suspense } from "react";
import RatingDetailSection from "@/app/rating/_components/RatingDetailSection";
import RatingLoading from "@/app/rating/_components/RatingLoading";
import { ratingContentTitle } from "@/app/rating/_lib/metadata";

export async function generateMetadata({ params }: PageProps<"/rating/[id]/dislike">): Promise<Metadata> {
  const { id } = await params;
  return { title: await ratingContentTitle(id) };
}

// 콘텐츠 상세의 싫어요 탭. 싫어요 후기 목록과 후기 작성 폼을 보여 준다.
export default function RatingDislikePage({ params }: PageProps<"/rating/[id]/dislike">) {
  return (
    <Suspense fallback={<RatingLoading variant="detail" />}>
      <RatingDetailSection params={params} sentiment="dislike" />
    </Suspense>
  );
}
