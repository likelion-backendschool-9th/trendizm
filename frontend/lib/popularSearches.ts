// 인기 검색어(#194). 메인 "많이 찾는 밈"과 사이드바 "지금 많이 찾는 단어"가 함께 쓴다.
// 백엔드가 최근 24시간 검색창에서 검색한 고유 방문자 수(로그인 회원은 회원, 비로그인은 IP 단위)로 상위 5개를 고르고
// (같은 단어의 공개 문서가 있고 3명 이상인 것만, 경고 단어 제외), 5분 동안 같은 결과를 준다.
// 누르면 그 검색어의 검색 결과 화면(lookupHref(keyword))으로 간다. from=search를 붙이지 않아 인기 단어가 스스로 오르지 않는다.

export const POPULAR_SEARCHES_PATH = "/api/activity/popular-searches";

export type PopularSearch = {
  /** 1부터 */
  rank: number;
  keyword: string;
  /** 그 전 24시간 순위와 비교한 변화. 양수는 오른 칸 수, 음수는 내린 칸 수, 0은 그대로. newEntry면 0 */
  change: number;
  /** 그 전 24시간 순위에 없던 검색어 */
  newEntry: boolean;
};
