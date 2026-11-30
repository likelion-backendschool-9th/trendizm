import { Suspense } from "react";
import ItemListSection from "@/app/item/_components/ItemListSection";
import ItemLoading from "@/app/item/_components/ItemLoading";

// 전체 질문 글 목록. ?page=로 페이지를 고른다(1부터).
export default function ItemPage({ searchParams }: PageProps<"/item">) {
  return (
    <Suspense fallback={<ItemLoading variant="list" />}>
      <ItemListSection searchParams={searchParams} />
    </Suspense>
  );
}
