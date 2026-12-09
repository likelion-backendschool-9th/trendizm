// 피드 화면에서 고른 클러스터 칩. 주소의 ?c=3,1에 둔다(새로 고침·뒤로 가기·전체/숏폼/롱폼 탭을 오가도 남게).
// 서버(VideoFeed)는 주소에서 읽어 목록 API에 cluster로 넘기고(서버에서 거른다), 브라우저는 칩·초기화·떠 있는 버튼이 같이 쓴다.

/** 주소에 쓰는 이름. /feed?c=3,1 */
export const CLUSTER_PARAM = "c";

/** 한 번에 거를 수 있는 클러스터 수(백엔드 FeedController.MAX_CLUSTER_FILTER) */
const MAX_SELECTED = 30;

/** ?c= 값을 클러스터 id 목록으로. 숫자가 아닌 것과 같은 id는 빼고, 고른 순서를 지킨다 */
export function parseClusterIds(value: string | string[] | null | undefined): number[] {
  const text = Array.isArray(value) ? value.join(",") : (value ?? "");
  const ids: number[] = [];
  for (const part of text.split(",")) {
    const id = Number(part.trim());
    if (Number.isSafeInteger(id) && id > 0 && !ids.includes(id)) {
      ids.push(id);
    }
  }
  return ids.slice(0, MAX_SELECTED);
}

/** 고른 클러스터를 붙인 주소. 없으면 ?c=를 뺀다 */
export function withClusters(path: string, ids: readonly number[]): string {
  return ids.length === 0 ? path : `${path}?${CLUSTER_PARAM}=${ids.join(",")}`;
}

/** 목록 API(GET /api/feeds)에 붙일 cluster 파라미터 */
export function appendClusterParams(query: URLSearchParams, ids: readonly number[]): URLSearchParams {
  for (const id of ids) {
    query.append("cluster", String(id));
  }
  return query;
}

/** 제목 옆의 칩 기준과 개수. 로그인하면 "(상위 10개)", 비로그인이면 "(인기 10개)" */
export function clusterCountLabel(loggedIn: boolean, count: number): string {
  return `(${loggedIn ? "상위" : "인기"} ${count}개)`;
}
