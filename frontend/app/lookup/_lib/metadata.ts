/**
 * 밈 검색 결과·의견 화면의 브라우저 탭 제목에 쓸 단어(#232). 주소의 slug를 풀어서 돌려준다.
 * 잘못 인코딩된 주소면 decodeURIComponent가 실패하므로 null을 돌려주고, 화면은 "밈 검색"만 보인다.
 */
export function wordFromSlug(slug: string): string | null {
  try {
    const word = decodeURIComponent(slug).trim();
    return word || null;
  } catch {
    return null;
  }
}
