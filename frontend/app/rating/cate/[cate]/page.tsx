import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import RatingListSection from "@/app/rating/_components/RatingListSection";
import RatingLoading from "@/app/rating/_components/RatingLoading";
import { findCategory } from "@/app/rating/_lib/categories";

export async function generateMetadata({ params }: PageProps<"/rating/cate/[cate]">): Promise<Metadata> {
  const { cate } = await params;
  const category = findCategory(cate);
  return { title: category ? `${category.name} · 호·불호 평점` : "호·불호 평점" };
}

// 대분류별 콘텐츠 목록. 예: /rating/cate/media
export default function RatingCategoryPage({
  params,
  searchParams,
}: PageProps<"/rating/cate/[cate]">) {
  return (
    <Suspense fallback={<RatingLoading variant="list" />}>
      <RatingCategoryList params={params} searchParams={searchParams} />
    </Suspense>
  );
}

async function RatingCategoryList({
  params,
  searchParams,
}: PageProps<"/rating/cate/[cate]">) {
  const { cate } = await params;
  if (!findCategory(cate)) {
    notFound();
  }

  return <RatingListSection cate={cate} searchParams={searchParams} />;
}
