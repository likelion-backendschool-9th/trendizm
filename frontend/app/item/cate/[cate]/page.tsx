import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import ItemListSection from "@/app/item/_components/ItemListSection";
import ItemLoading from "@/app/item/_components/ItemLoading";
import { findCategory } from "@/app/item/_lib/categories";

export async function generateMetadata({ params }: PageProps<"/item/cate/[cate]">): Promise<Metadata> {
  const { cate } = await params;
  const category = findCategory(cate);
  return { title: category ? `${category.name} · 트렌드 아이템` : "트렌드 아이템" };
}

// 대분류별 질문 글 목록. 예: /item/cate/fashion
export default function ItemCategoryPage({
  params,
  searchParams,
}: PageProps<"/item/cate/[cate]">) {
  return (
    <Suspense fallback={<ItemLoading variant="list" />}>
      <ItemCategoryList params={params} searchParams={searchParams} />
    </Suspense>
  );
}

async function ItemCategoryList({
  params,
  searchParams,
}: PageProps<"/item/cate/[cate]">) {
  const { cate } = await params;
  if (!findCategory(cate)) {
    notFound();
  }

  return <ItemListSection cate={cate} searchParams={searchParams} />;
}
