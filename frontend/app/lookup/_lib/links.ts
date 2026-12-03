/** 검색 결과 화면 주소. url은 "사이트 주소와 함께 검색", meme은 그 문서를 바로 열 때 넘긴다 */
export function lookupHref(word: string, query: { url?: string; meme?: number; sort?: string } = {}): string {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query)) {
    if (value) {
      params.set(key, String(value));
    }
  }
  const path = `/lookup/${encodeURIComponent(word)}`;
  return params.size > 0 ? `${path}?${params}` : path;
}

/** 저장한 썸네일 파일명 → 이미지 주소 */
export function thumbnailSrc(filename: string): string {
  return `/api/lookup/memes/thumbnails/${encodeURIComponent(filename)}`;
}
