import Link from "next/link";
import styles from "@/app/page.module.css";
import type { RankingCategory, RankingPlatform, RankingSnapshot, RankingTabs } from "@/app/ranking/_lib/types";
import { serverFetch } from "@/lib/api/server";

// 메인페이지의 플랫폼별 트렌드 순위. 앞의 세 플랫폼의 1~3위를 세 칸에 나란히 보여 준다.
// 순위는 카테고리마다 따로라서 첫 카테고리의 것을 쓴다. 나머지 플랫폼은 아래 한 줄로 이름만 알린다.
// serverFetch를 부르므로 app/page.tsx에서 <Suspense>로 감싼다.
// 순위 변화(NEW, ↑2)는 응답에 없어서 그리지 않는다.

/** 칸으로 보여 줄 플랫폼 수 */
const PLATFORM_COUNT = 3;
/** 플랫폼마다 보여 줄 순위 수 */
const TOP_COUNT = 3;

/** 2026-11-28T18:04:10 → 11.28 18:04 */
function formatCollectedAt(value: string): string {
  const [date, time = ""] = value.split("T");
  const [, month, day] = date.split("-");
  return `${month}.${day} ${time.slice(0, 5)}`;
}

export default async function HomeRanking() {
  let tabs: RankingTabs;
  try {
    tabs = await serverFetch<RankingTabs>("/api/rankings/tabs");
  } catch {
    // 메인페이지는 한 구역이 실패해도 나머지를 보여 준다
    return <p className={`b-empty ${styles.blockEmpty}`}>순위를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.</p>;
  }

  const [category] = tabs.categories;
  const platforms = tabs.platforms.slice(0, PLATFORM_COUNT);
  if (!category || platforms.length === 0) {
    return <p className={`b-empty ${styles.blockEmpty}`}>아직 수집된 순위가 없어요.</p>;
  }

  // 한 플랫폼을 못 불러와도 나머지 칸은 보여 준다(못 불러온 칸은 null)
  const snapshots = await Promise.all(
    platforms.map((platform) => {
      const query = new URLSearchParams({ platform: platform.slug, category: category.slug });
      return serverFetch<RankingSnapshot>(`/api/rankings?${query}`).catch(() => null);
    }),
  );
  const rest = tabs.platforms.slice(PLATFORM_COUNT);

  return (
    <>
      <div className={styles.rank3}>
        {platforms.map((platform, index) => (
          <RankColumn key={platform.slug} platform={platform} category={category} snapshot={snapshots[index]} />
        ))}
      </div>
      {rest.length > 0 && (
        <p className="b-mut b-fs-meta">
          {rest.map((platform) => platform.label).join(" · ")}의 트렌드도 전체 순위에서 확인하세요.
        </p>
      )}
    </>
  );
}

function RankColumn({
  platform,
  category,
  snapshot,
}: {
  platform: RankingPlatform;
  category: RankingCategory;
  /** 불러오지 못했으면 null */
  snapshot: RankingSnapshot | null;
}) {
  const rankings = snapshot?.rankings.slice(0, TOP_COUNT) ?? [];
  const boardHref = `/ranking/${platform.slug}/${category.slug}`;

  return (
    <div className={styles.rankCol}>
      <div className={styles.rankHead}>
        <span className="b-plat" data-platform={platform.slug}>
          {platform.label}
        </span>
        <span className={`b-mut num ${styles.rankTime}`}>
          {category.title}
          {snapshot?.collectedAt && ` · ${formatCollectedAt(snapshot.collectedAt)} 기준`}
        </span>
      </div>
      {rankings.length === 0 ? (
        <p className={`b-mut b-fs-small ${styles.rankNone}`}>
          {snapshot ? "아직 수집된 순위가 없어요." : "순위를 불러오지 못했어요."}
        </p>
      ) : (
        <ol>
          {rankings.map((ranking) => (
            <li key={ranking.id}>
              <Link href={boardHref} className={styles.rankRow}>
                <span className={`num ${styles.rankNum}`}>{ranking.rank}</span>
                <span className={styles.rankKeyword}>{ranking.keyword}</span>
              </Link>
            </li>
          ))}
        </ol>
      )}
    </div>
  );
}

/** 불러오는 동안 같은 높이로 자리를 잡아 둔다 */
export function HomeRankingSkeleton() {
  return <span aria-hidden="true" className={`b-skel ${styles.rankSkeleton}`} />;
}
