import { unstable_rethrow } from "next/navigation";
import HomeLatestMemesView, { type HomeMeme } from "@/app/_home/HomeLatestMemesView";
import styles from "@/app/page.module.css";
import { serverFetch } from "@/lib/api/server";
import type { PageResponse } from "@/lib/api/types";

// 홈 검색 오른쪽 상자. 서버에서 최근 등록된 밈 3개를 그려 둔다(비로그인은 이 목록이 그대로 보인다).
// 로그인 회원은 브라우저에서 최근 본 밈으로 바꾼다(HomeLatestMemesView).
// serverFetch를 부르므로 app/page.tsx에서 <Suspense>로 감싼다. 실패해도 이 상자만 안내로 바뀌고 홈의 다른 구역은 그대로다.

const LATEST_PATH = "/api/lookup/memes?sort=latest&page=0&size=3";

type MemeRow = {
  id: number;
  word: string;
  title: string | null;
  warned: boolean;
};

export default async function HomeLatestMemes() {
  let latest: HomeMeme[] = [];
  let failed = false;
  try {
    const page = await serverFetch<PageResponse<MemeRow>>(LATEST_PATH);
    latest = page.content.slice(0, 3).map(toHomeMeme);
  } catch (error) {
    unstable_rethrow(error);
    failed = true;
  }
  return <HomeLatestMemesView latest={latest} failed={failed} />;
}

function toHomeMeme(row: MemeRow): HomeMeme {
  return { id: row.id, word: row.word, title: row.title, warned: row.warned };
}

/** 최근 등록 목록이 도착하기 전. 목록 3줄과 같은 높이를 차지한다 */
export function HomeLatestMemesFallback() {
  return (
    <aside className={styles.today} aria-busy="true" aria-label="최근 등록된 밈을 불러오는 중">
      <div className={styles.todayHead}>
        <h2 className={styles.todayTitle}>최근 등록된 밈</h2>
      </div>
      <ul className={styles.todayList}>
        {Array.from({ length: 3 }, (_, index) => (
          <li key={index} aria-hidden="true">
            <span className={styles.todaySkelTag} />
            <span className={styles.todaySkelLine} />
          </li>
        ))}
      </ul>
    </aside>
  );
}
