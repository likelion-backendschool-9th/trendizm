import Link from "next/link";
import { unstable_rethrow } from "next/navigation";
import { serverFetch } from "@/lib/api/server";
import { lookupHref } from "@/lib/lookupLinks";
import { POPULAR_SEARCHES_PATH, type PopularSearch } from "@/lib/popularSearches";

// 메인페이지 검색 상자 아래 "많이 찾는 밈"의 단어 칩. 인기 검색어 API로 그린다(lib/popularSearches.ts).
// serverFetch를 부르므로 app/page.tsx에서 <Suspense>로 감싼다. 불러오지 못하거나 아직 집계가 없으면 안내 한 줄을 보인다.

export default async function HomePopular() {
  let popular: PopularSearch[];
  try {
    popular = await serverFetch<PopularSearch[]>(POPULAR_SEARCHES_PATH);
  } catch (error) {
    // Next 내부 오류는 삼키지 않고 다시 던진다(#176). 메인페이지는 한 구역이 실패해도 나머지를 보여 준다
    unstable_rethrow(error);
    return <span className="b-mut">지금은 불러오지 못했어요</span>;
  }
  if (popular.length === 0) {
    return <span className="b-mut">아직 집계된 검색어가 없어요</span>;
  }
  return popular.map((item) => (
    <Link key={item.keyword} href={lookupHref(item.keyword)} className="b-chip">
      {item.keyword}
    </Link>
  ));
}
