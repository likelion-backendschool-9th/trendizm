import { toApiPage } from "@/lib/api/types";
import type { OpinionSort } from "@/lib/lookupLinks";

// 검색 결과, 의견 상세, 최근 등록된 문서가 주소의 쿼리를 같은 규칙으로 읽는다.

export type SearchParams = Record<string, string | string[] | undefined>;

/** 주소창에 터무니없이 큰 ?page=를 넣어도 백엔드가 받을 수 있는 값으로 보낸다 */
const MAX_PAGE = 10_000;

/** ?meme=1&meme=2처럼 여러 번 쓴 값은 첫 번째만 쓴다 */
export const first = (value: string | string[] | undefined) => (Array.isArray(value) ? value[0] : value);

/** ?page=를 0부터 시작하는 값으로. 잘못된 값이면 첫 페이지다 */
export function readPage(query: SearchParams): number {
  return Math.min(toApiPage(first(query.page)), MAX_PAGE);
}

/** ?sort=, ?page=. 잘못된 값이면 신뢰도순, 첫 페이지로 본다. page는 0부터다 */
export function readListPosition(query: SearchParams): { sort: OpinionSort; page: number } {
  return {
    sort: first(query.sort) === "latest" ? "latest" : "trust",
    page: readPage(query),
  };
}
