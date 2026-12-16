import { notFound } from "next/navigation";
import ItemList from "@/app/item/_components/ItemList";
import { isItemQuestionSort, type ItemQuestionSummary } from "@/app/item/_lib/types";
import RefreshAfterReissue from "@/components/RefreshAfterReissue";
import { fetchAsViewer, renderedAsGuest } from "@/lib/api/viewer";
import { ApiError, toApiPage, type PageResponse } from "@/lib/api/types";

const PAGE_SIZE = 10;

type ItemListSectionProps = {
  cate?: string;
  subcate?: string;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
};

// 질문 글 목록을 불러와 보여 준다. 세 목록 페이지가 <Suspense> 안에서 같이 쓴다.
// 없는 카테고리 slug면 백엔드가 400 ITEM_INVALID_CATEGORY를 주므로 404 화면을 보여 준다.
export default async function ItemListSection({
  cate,
  subcate,
  searchParams,
}: ItemListSectionProps) {
  const params = await searchParams;
  const page = Array.isArray(params.page) ? params.page[0] : params.page;
  const sortParam = Array.isArray(params.sort) ? params.sort[0] : params.sort;
  const sort = isItemQuestionSort(sortParam) ? sortParam : "latest";
  const query = new URLSearchParams({
    page: String(toApiPage(page)),
    size: String(PAGE_SIZE),
  });
  if (cate) {
    query.set("category", cate);
  }
  if (subcate) {
    query.set("subcategory", subcate);
  }
  // 주소에 sort가 있으면 그대로 넘긴다. 없는 값(빈 값·대문자·NBSP)은 백엔드가 400으로 거절한다.
  // 고르지 않았거나 최신순이면 주소에 없으므로 요청에도 넣지 않는다.
  if (sortParam !== undefined) {
    query.set("sort", sortParam);
  }

  // 액세스 토큰만 만료된 회원은 비로그인으로 그려지므로(차단한 회원의 글이 보임), 브라우저가 재발급한 뒤 다시 그리게 한다
  const asGuest = await renderedAsGuest();
  let questions: PageResponse<ItemQuestionSummary>;
  try {
    // 로그인했으면 내가 차단한 회원의 글이 빠지도록 보는 사람 기준으로 부른다
    questions = await fetchAsViewer<PageResponse<ItemQuestionSummary>>(`/api/items?${query}`);
  } catch (error) {
    if (error instanceof ApiError && error.code === "ITEM_INVALID_CATEGORY") {
      notFound();
    }
    throw error;
  }

  return (
    <>
      {asGuest && <RefreshAfterReissue />}
      <ItemList cate={cate} subcate={subcate} sort={sort} questions={questions} />
    </>
  );
}
