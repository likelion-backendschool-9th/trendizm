import Link from "next/link";
import { unstable_rethrow } from "next/navigation";
import styles from "@/app/page.module.css";
import type { RankingCategory, RankingPlatform, RankingSnapshot, RankingTabs } from "@/app/ranking/_lib/types";
import { serverFetch } from "@/lib/api/server";

// 메인페이지의 플랫폼별 트렌드 순위. 세 플랫폼의 1~3위를 세 칸에 나란히 보여 준다.
// 카테고리는 플랫폼마다 따로 있어서(GET /api/rankings/tabs?platform=) 칸마다 그 플랫폼의 첫 카테고리 순위를 쓴다.
// 칸은 순위가 있는 플랫폼을 탭 순서대로 먼저 채우고, 모자라면 불러오지 못한 플랫폼, 순위가 없는 플랫폼 순으로 채운다.
// 그래서 수집하지 않는 플랫폼이 앞 탭에 있어도 순위가 있는 플랫폼이 밀려나지 않는다. 나머지 플랫폼은 아래 한 줄로 이름만 알리고, 카테고리가 없는 플랫폼은 준비 중으로 알린다.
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
  } catch (error) {
    // Next 내부 오류(미리 그리기 중단, notFound·redirect 등)는 삼키지 않고 다시 던진다(#176)
    unstable_rethrow(error);
    // 메인페이지는 한 구역이 실패해도 나머지를 보여 준다
    return <p className={`b-empty ${styles.blockEmpty}`}>순위를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.</p>;
  }

  if (tabs.platforms.length === 0) {
    return <p className={`b-empty ${styles.blockEmpty}`}>아직 수집된 순위가 없어요.</p>;
  }

  // 플랫폼마다 첫 카테고리와 순위를 받는다. 한 플랫폼을 못 불러와도 나머지 칸은 보여 준다
  const loaded = await Promise.all(
    tabs.platforms.map(async (platform) => ({ platform, column: await loadColumn(platform) })),
  );
  // 순위가 있는 플랫폼, 불러오지 못한 플랫폼(잠깐 실패한 것일 수 있다), 순위가 없는 플랫폼 순서로 모은다.
  // 같은 무리 안에서는 탭 순서를 지킨다
  const order = ({ column }: (typeof loaded)[number]) =>
    (column.snapshot?.rankings.length ?? 0) > 0 ? 0 : column.failed ? 1 : 2;
  const shown = [0, 1, 2]
    .flatMap((group) => loaded.filter((entry) => order(entry) === group))
    .slice(0, PLATFORM_COUNT);
  const rest = loaded.filter((entry) => !shown.includes(entry));
  // 카테고리가 하나도 없는 플랫폼은 아직 수집을 시작하지 않은 것이라 준비 중으로 따로 알린다(Threads·X)
  const preparing = rest.filter(({ column }) => !column.failed && column.category === null).map(({ platform }) => platform);
  const others = rest.filter((entry) => !preparing.includes(entry.platform)).map(({ platform }) => platform);

  return (
    <>
      <div className={styles.rank3}>
        {shown.map(({ platform, column }) => (
          <RankColumn key={platform.slug} platform={platform} column={column} />
        ))}
      </div>
      {others.length > 0 && (
        <p className="b-mut b-fs-meta">
          {others.map((platform) => platform.label).join(" · ")}의 트렌드도 전체 순위에서 확인하세요.
        </p>
      )}
      {preparing.length > 0 && (
        <p className="b-mut b-fs-meta">
          {preparing.map((platform) => platform.label).join(" · ")} 순위는 준비 중이에요.
        </p>
      )}
    </>
  );
}

/**
 * 한 칸의 내용. 카테고리가 없으면 category가 null이다.
 * 카테고리 목록이나 순위를 불러오지 못했으면 failed가 true다
 */
type Column = { category: RankingCategory | null; snapshot: RankingSnapshot | null; failed: boolean };

async function loadColumn(platform: RankingPlatform): Promise<Column> {
  let category: RankingCategory | undefined;
  try {
    const query = new URLSearchParams({ platform: platform.slug });
    [category] = (await serverFetch<RankingTabs>(`/api/rankings/tabs?${query}`)).categories;
  } catch (error) {
    unstable_rethrow(error);
    return { category: null, snapshot: null, failed: true };
  }
  if (!category) {
    return { category: null, snapshot: null, failed: false };
  }
  const query = new URLSearchParams({ platform: platform.slug, category: category.slug });
  let snapshot: RankingSnapshot;
  try {
    snapshot = await serverFetch<RankingSnapshot>(`/api/rankings?${query}`);
  } catch (error) {
    unstable_rethrow(error);
    return { category, snapshot: null, failed: true };
  }
  return { category, snapshot, failed: false };
}

function RankColumn({ platform, column }: { platform: RankingPlatform; column: Column }) {
  const { category, snapshot, failed } = column;
  const rankings = snapshot?.rankings.slice(0, TOP_COUNT) ?? [];
  // 카테고리가 없으면 플랫폼 화면(/ranking/{platform})으로 보낸다. 그 화면이 '순위는 준비 중입니다'를 보인다
  const boardHref = category ? `/ranking/${platform.slug}/${category.slug}` : `/ranking/${platform.slug}`;

  return (
    <div className={styles.rankCol}>
      <div className={styles.rankHead}>
        <span className="b-plat" data-platform={platform.slug}>
          {platform.label}
        </span>
        <span className={`b-mut num ${styles.rankTime}`}>
          {category?.title}
          {snapshot?.collectedAt && ` · ${formatCollectedAt(snapshot.collectedAt)} 기준`}
        </span>
      </div>
      {rankings.length === 0 ? (
        <p className={`b-mut b-fs-small ${styles.rankNone}`}>
          {failed
            ? "순위를 불러오지 못했어요."
            : category === null
              ? // 카테고리가 없는 플랫폼은 아직 수집을 시작하지 않은 것이라 아래 안내와 같이 준비 중으로 알린다(Threads·X)
                "순위는 준비 중이에요."
              : "아직 수집된 순위가 없어요."}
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
