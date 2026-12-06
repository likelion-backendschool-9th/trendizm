// 밈 검색 화면 주소. 메인·챗봇·밈 검색이 함께 쓴다.

/** 의견 목록 정렬: 신뢰도순, 최신순 */
export type OpinionSort = "trust" | "latest";

/** 의견 목록에서 보던 자리. 기본값(신뢰도순, 1쪽)은 주소에 쓰지 않는다 */
type ListPosition = {
  sort?: OpinionSort;
  /** 화면의 페이지 번호(1부터) */
  page?: number;
};

/**
 * 검색 결과 화면 주소. url은 "사이트 주소와 함께 검색", meme은 그 문서를 바로 열 때 넘긴다.
 * from: "search"는 검색창에서 입력한 검색에만 붙인다. 붙은 검색만 인기 검색어에 센다(인기 단어를 눌러 들어온 검색은 세지 않는다, #194)
 */
export function lookupHref(
  word: string,
  query: ListPosition & { url?: string; meme?: number; from?: "search" } = {},
): string {
  const params = positionParams(query);
  if (query.url) {
    params.set("url", query.url);
  }
  if (query.from) {
    params.set("from", query.from);
  }
  if (query.meme) {
    params.set("meme", String(query.meme));
  }
  return withParams(`/lookup/${encodeURIComponent(word)}`, params);
}

/** 의견 상세 화면 주소. 보던 자리를 넘기면 상세의 "목록으로"가 그 자리로 돌아간다 */
export function opinionHref(word: string, opinionId: number, position: ListPosition = {}): string {
  return withParams(`/lookup/${encodeURIComponent(word)}/${opinionId}`, positionParams(position));
}

/** 의견 쓰기 화면 주소. meme은 있는 문서에 쓸 때, url은 새 출처로 쓸 때 미리 채울 주소 */
export function newOpinionHref(word: string, query: { meme?: number; url?: string } = {}): string {
  const params = new URLSearchParams();
  if (query.meme) {
    params.set("meme", String(query.meme));
  }
  if (query.url) {
    params.set("url", query.url);
  }
  return withParams(`/lookup/${encodeURIComponent(word)}/new`, params);
}

/** youtube.com/...처럼 https:// 없이 넣은 주소에 https://를 붙인다 */
export function withHttps(url: string): string {
  return /^https?:\/\//i.test(url) ? url : `https://${url}`;
}

/** 저장한 썸네일 파일명 → 이미지 주소 */
export function thumbnailSrc(filename: string): string {
  return `/api/lookup/memes/thumbnails/${encodeURIComponent(filename)}`;
}

function positionParams({ sort, page }: ListPosition): URLSearchParams {
  const params = new URLSearchParams();
  if (sort && sort !== "trust") {
    params.set("sort", sort);
  }
  if (page && page > 1) {
    params.set("page", String(page));
  }
  return params;
}

function withParams(path: string, params: URLSearchParams): string {
  return params.size > 0 ? `${path}?${params}` : path;
}
