import { unstable_rethrow } from "next/navigation";
import { Suspense } from "react";
import HomeLatestMemesView, { type HomeMeme } from "@/app/_home/HomeLatestMemesView";
import styles from "@/app/page.module.css";
import { serverFetch } from "@/lib/api/server";
import { renderedAsGuest } from "@/lib/api/viewer";
import type { PageResponse } from "@/lib/api/types";

// 홈 검색 오른쪽 상자. 서버에서 최근 등록된 밈 3개를 그려 둔다(비로그인은 이 목록이 그대로 보인다).
// 로그인 회원은 브라우저에서 최근 본 밈으로 바꾼다(HomeLatestMemesView).
// 로그인 쿠키가 있으면 처음부터 빈 칸(스켈레톤)으로 그려서, 최근 등록 목록이 잠깐 보였다가 바뀌지 않게 한다.
// 쿠키와 목록은 이 안의 <Suspense>에서 읽는다(밖에서 쿠키를 읽으면 홈 사전 렌더링이 실패한다).
// 대체 화면은 로그인 여부를 모르므로 제목 자리도 빈 칸으로 그린다. 실패해도 이 상자만 안내로 바뀌고 홈의 다른 구역은 그대로다.

const LATEST_PATH = "/api/lookup/memes?sort=latest&page=0&size=3";

type MemeRow = {
  id: number;
  word: string;
  title: string | null;
  warned: boolean;
};

export default function HomeLatestMemes() {
  return (
    <Suspense fallback={<HomeLatestMemesFallback />}>
      <LatestMemesBox />
    </Suspense>
  );
}

async function LatestMemesBox() {
  // 실패하면 null. 목록이 비었는지와 실패를 구별한다
  const [guest, page] = await Promise.all([
    renderedAsGuest(),
    serverFetch<PageResponse<MemeRow>>(LATEST_PATH).catch((error: unknown) => {
      unstable_rethrow(error);
      return null;
    }),
  ]);
  const latest = page ? page.content.slice(0, 3).map(toHomeMeme) : [];
  return <HomeLatestMemesView latest={latest} failed={page === null} signedIn={!guest} />;
}

function toHomeMeme(row: MemeRow): HomeMeme {
  return { id: row.id, word: row.word, title: row.title, warned: row.warned };
}

/** 로그인 여부와 목록이 정해지기 전. 제목은 아직 모르므로 막대로 두고, 목록 3줄과 같은 높이를 차지한다 */
function HomeLatestMemesFallback() {
  return (
    <aside className={styles.today} aria-busy="true" aria-label="최근 밈을 불러오는 중">
      <div className={styles.todayHead}>
        <span className={styles.todaySkelTitle} aria-hidden="true" />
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
