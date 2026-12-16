import Link from "next/link";
import { Suspense } from "react";
import {
  ClusterChips,
  ClusterFloatingButton,
  ClusterReset,
  ClusterSelectionProvider,
  clusterChipClass,
  FeedTabs,
  FeedTabsFallback,
} from "@/app/feed/_components/ClusterFilter";
import FeedGrid from "@/app/feed/_components/FeedGrid";
import styles from "@/app/feed/_components/VideoFeed.module.css";
import { CLUSTER_PARAM, clusterCountLabel, parseClusterIds, withClusters } from "@/app/feed/_lib/clusterFilter";
import { FEED_CLOSED_MESSAGE, toFeedVideo } from "@/app/feed/_lib/format";
import { loadFeeds, loadKeywords, loadPlatformLabels, requestTime, type FeedLoad } from "@/app/feed/_lib/load";
import type { FeedKind, PlatformLabels, PreviewCluster } from "@/app/feed/_lib/types";
import Icon from "@/components/Icon";
import RefreshAfterReissue from "@/components/RefreshAfterReissue";
import { renderedAsGuest } from "@/lib/api/viewer";

type Variant = "all" | FeedKind;

/** 페이지가 넘겨주는 주소의 쿼리. 고른 클러스터(?c=)를 읽는다 */
type SearchParams = Promise<Record<string, string | string[] | undefined>>;

// 전체 탭에서는 숏폼을 두 줄, 롱폼을 네 줄까지만 보인다. 한 줄의 칸 수는 화면 폭에 따라 달라서(VideoFeed.module.css),
// 가장 넓을 때 필요한 만큼 받고 넘치는 것은 CSS가 숨긴다. 나머지는 각 탭에서 본다.
/** 숏폼: 최대 7칸 × 2줄 */
const SHORT_PREVIEW_COUNT = 14;
/** 롱폼: 최대 4칸 × 4줄 */
const LONG_PREVIEW_COUNT = 16;
/** 숏폼·롱폼 탭에서 처음 받는 수이자 '더보기'로 한 번에 더 받는 수 */
const PAGE_SIZE = 12;

// 탭 순서: 전체 · 숏폼 · 롱폼
const TABS: { variant: Variant; label: string; href: string }[] = [
  { variant: "all", label: "전체", href: "/feed" },
  { variant: "short", label: "숏폼", href: "/feed/short" },
  { variant: "long", label: "롱폼", href: "/feed/long" },
];

const KIND_LABEL: Record<FeedKind, string> = { long: "롱폼", short: "숏폼" };

// 와이어프레임: 피드 (롱폼), 피드 (숏폼)
// /feed(전체), /feed/long, /feed/short가 함께 쓴다.
// 와이어프레임에 없던 것: 전체/숏폼/롱폼 전환(화면을 오갈 길이 없어서 제목 옆에 추가)과 전체 탭.
// 제목과 탭은 바로 그리고, 보는 사람에 따라 달라지는 것(클러스터 설정 버튼, 클러스터 목록, 영상)은 <Suspense> 안에서 불러온다.
// - 키워드와 영상은 로그인 쿠키가 있으면 그 회원에게 맞춘 목록이다(fetchAsViewer).
// - 로그인 회원의 첫 목록 요청은 모아 둔 클릭을 반영해 회원 클러스터를 다시 계산한다(백엔드 FeedService.getFeeds).
//   키워드와 영상(전체 탭은 숏폼·롱폼도)을 동시에 불러서, 반영한 직후 한 번은 키워드나 한쪽 목록이 예전 클러스터 기준일 수 있다.
//   다음에 그리면 맞는다. 차례로 부르면 그만큼 늦게 보여서 알려진 동작으로 둔다.
// - 영상을 누르면 원래 게시물을 새 탭으로 연다(FeedLink).
// - 클러스터 칩을 고르면 주소(?c=)가 바뀌고, 영상은 그 클러스터로 거른 목록이다(ClusterFilter, 서버에서 거른다).
export default function VideoFeed({ variant, searchParams }: { variant: Variant; searchParams: SearchParams }) {
  return (
    <main className="page container">
      <ClusterSelectionProvider>
        <section>
          <header className={`page-head ${styles.head}`}>
            <div className={styles.titleRow}>
              <h1 className="page-title">알고리즘 클러스터</h1>
              <Suspense fallback={null}>
                <KeywordCount />
              </Suspense>
              <Suspense fallback={<SettingsButton />}>
                <KeywordSettings />
              </Suspense>
              <Suspense fallback={null}>
                <KeywordReset />
              </Suspense>
            </div>
            <Suspense fallback={<FeedTabsFallback tabs={TABS} current={variant} />}>
              <FeedTabs tabs={TABS} current={variant} />
            </Suspense>
          </header>

          <Suspense fallback={<KeywordsSkeleton />}>
            <Keywords />
          </Suspense>
        </section>

        <Suspense fallback={<FeedsSkeleton variant={variant} />}>
          <Feeds variant={variant} searchParams={searchParams} />
        </Suspense>
      </ClusterSelectionProvider>
    </main>
  );
}

/**
 * 클러스터 설정(/mypage/clusters)으로 가는 버튼. 로그인 회원만 누를 수 있고, 비로그인은 흐리게 두고 누를 수 없다.
 * 액세스 토큰 없이 그렸으면 브라우저에서 로그인을 확인한 뒤(RefreshAfterReissue) 로그인 상태면 다시 그린다.
 * 그러면 버튼과 함께 키워드·영상도 그 회원에게 맞춘 목록으로 바뀐다.
 */
async function KeywordSettings() {
  if (await renderedAsGuest()) {
    return (
      <>
        <RefreshAfterReissue />
        <SettingsButton />
      </>
    );
  }
  return (
    <Link
      href="/mypage/clusters"
      // 로그인이 필요한 화면이라 미리 불러오지 않는다(누를 때 proxy.ts가 로그인을 확인하게)
      prefetch={false}
      aria-label="클러스터 설정"
      className="btn btn-ghost btn-icon btn-pill"
    >
      <Icon name="settings" />
    </Link>
  );
}

/** 누를 수 없는 클러스터 설정 버튼(비로그인, 불러오는 중) */
function SettingsButton() {
  return (
    <button
      type="button"
      disabled
      aria-label="클러스터 설정"
      title="로그인하면 클러스터를 설정할 수 있어요"
      className={`btn btn-ghost btn-icon btn-pill ${styles.settingsDisabled}`}
    >
      <Icon name="settings" />
    </button>
  );
}

/** 제목 옆의 칩 기준과 개수. 로그인하면 "(상위 30개)", 비로그인이면 "(인기 30개)" */
async function KeywordCount() {
  const [clusters, asGuest] = await Promise.all([loadKeywords(), renderedAsGuest()]);
  if (clusters.length === 0) {
    return null;
  }
  return <span className={styles.keywordCount}>{clusterCountLabel(!asGuest, clusters.length)}</span>;
}

/** 선택 초기화. 지금 칩에 있는 클러스터를 골랐을 때만 보인다 */
async function KeywordReset() {
  const clusters = await loadKeywords();
  return clusters.length === 0 ? null : <ClusterReset clusters={clusters} />;
}

/** 클러스터 칩. 누르면 그 클러스터의 영상만 보인다. 칩이 화면 위로 지나가면 오른쪽 아래 버튼으로 같은 칩을 고른다 */
async function Keywords() {
  const [clusters, asGuest] = await Promise.all([loadKeywords(), renderedAsGuest()]);
  if (clusters.length === 0) {
    return null;
  }
  return (
    <div>
      <Suspense fallback={<ChipsFallback clusters={clusters} />}>
        <ClusterChips clusters={clusters} />
        <ClusterFloatingButton clusters={clusters} countLabel={clusterCountLabel(!asGuest, clusters.length)} />
      </Suspense>
    </div>
  );
}

/** 주소를 읽기 전(서버에서 그릴 때)의 칩. 고른 상태 없이 그린다 */
function ChipsFallback({ clusters }: { clusters: PreviewCluster[] }) {
  return (
    <ul className={styles.keywordList}>
      {clusters.map((cluster) => (
        <li key={cluster.id}>
          <button type="button" className={clusterChipClass(cluster)} aria-pressed={false}>
            {cluster.name}
          </button>
        </li>
      ))}
    </ul>
  );
}

/** 키워드를 불러오는 동안 자리를 잡아 둔다. 폭은 키워드 이름 길이처럼 보이게 섞었다 */
const KEYWORD_SKELETON_WIDTHS = [72, 96, 60, 84, 110, 68, 90, 76, 64, 100, 80, 70];

function KeywordsSkeleton() {
  return (
    <div aria-hidden>
      <ul className={styles.keywordList}>
        {KEYWORD_SKELETON_WIDTHS.map((width, index) => (
          <li key={index} className={`skeleton ${styles.keywordSkeleton}`} style={{ width }} />
        ))}
      </ul>
    </div>
  );
}

async function Feeds({ variant, searchParams }: { variant: Variant; searchParams: SearchParams }) {
  const asGuest = await renderedAsGuest();
  // 주소의 id 중 지금 칩에 있는 것만 쓴다. 로그인 전후로 칩이 바뀌었거나 다른 사람이 보낸 주소면, 화면에 없는 칩으로
  // 걸러져서 풀 방법이 없어진다. 칩 목록(loadKeywords)은 같은 요청 안에서 한 번만 부른다(cache)
  const [chips, query] = await Promise.all([loadKeywords(), searchParams]);
  const clusterIds = parseClusterIds(query[CLUSTER_PARAM]).filter((id) => chips.some((chip) => chip.id === id));

  if (variant === "all") {
    const [labels, shorts, longs] = await Promise.all([
      loadPlatformLabels(),
      loadFeeds("short", SHORT_PREVIEW_COUNT, clusterIds),
      loadFeeds("long", LONG_PREVIEW_COUNT, clusterIds),
    ]);
    if (shorts.status === "closed" || longs.status === "closed") {
      return <p className={`empty ${styles.all}`}>{FEED_CLOSED_MESSAGE}</p>;
    }
    const now = await requestTime();
    // 전체: 숏폼을 먼저 한 줄로, 그 아래 롱폼을 격자로 둔다. 갈래마다 제목과 그 탭으로 가는 링크를 둔다.
    return (
      <div className={styles.all}>
        {(["short", "long"] as const).map((kind) => (
          <section key={kind} aria-labelledby={`feed-${kind}`}>
            <header className="section-head">
              <h2 id={`feed-${kind}`} className="section-title">
                {KIND_LABEL[kind]}
              </h2>
              <Link
                href={withClusters(`/feed/${kind}`, clusterIds)}
                className="section-more"
              >
                더 보기 <Icon name="chevron-right" size={14} strokeWidth={2} />
              </Link>
            </header>
            <FeedList
              kind={kind}
              load={kind === "long" ? longs : shorts}
              labels={labels}
              now={now}
              recordClick={!asGuest}
              clusterIds={clusterIds}
              preview
            />
          </section>
        ))}
      </div>
    );
  }

  const [labels, load] = await Promise.all([loadPlatformLabels(), loadFeeds(variant, PAGE_SIZE, clusterIds)]);
  const now = await requestTime();
  return (
    <section aria-label={`${KIND_LABEL[variant]} 피드`} className={styles.feed}>
      <FeedList
        kind={variant}
        load={load}
        labels={labels}
        now={now}
        recordClick={!asGuest}
        clusterIds={clusterIds}
      />
    </section>
  );
}

/** 불러온 결과에 따라 격자나 안내를 그린다 */
function FeedList({
  kind,
  load,
  labels,
  now,
  recordClick,
  clusterIds,
  preview = false,
}: {
  kind: FeedKind;
  load: FeedLoad;
  labels: PlatformLabels;
  now: number;
  recordClick: boolean;
  clusterIds: number[];
  preview?: boolean;
}) {
  if (load.status === "closed") {
    return <p className="empty">{FEED_CLOSED_MESSAGE}</p>;
  }
  if (load.status === "failed") {
    return <p className="empty">영상을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.</p>;
  }
  if (load.feeds.length === 0) {
    return (
      <p className="empty">
        {clusterIds.length > 0
          ? `고른 클러스터의 ${KIND_LABEL[kind]} 영상이 아직 없어요.`
          : `아직 보여 줄 ${KIND_LABEL[kind]} 영상이 없어요.`}
      </p>
    );
  }
  const videos = load.feeds.map((feed) => toFeedVideo(feed, labels, now));
  return (
    <FeedGrid
      // 로그인을 확인한 뒤 다시 그려 목록이 바뀌면(RefreshAfterReissue) '더보기'로 붙인 것까지 새 목록으로 바꾼다
      key={`${clusterIds.join(",")}|${videos.map((video) => video.id).join(",")}`}
      kind={kind}
      videos={videos}
      nextCursor={preview ? null : load.nextCursor}
      pageSize={PAGE_SIZE}
      labels={labels}
      recordClick={recordClick}
      clusterIds={clusterIds}
      preview={preview}
    />
  );
}

/** 영상을 불러오는 동안의 자리. 칸 모양은 실제 격자와 같다 */
function FeedsSkeleton({ variant }: { variant: Variant }) {
  if (variant === "all") {
    return (
      <div className={styles.all} aria-hidden>
        {(["short", "long"] as const).map((kind) => (
          <section key={kind}>
            <header className="section-head">
              <h2 className="section-title">{KIND_LABEL[kind]}</h2>
            </header>
            <GridSkeleton kind={kind} count={kind === "long" ? LONG_PREVIEW_COUNT : SHORT_PREVIEW_COUNT} preview />
          </section>
        ))}
      </div>
    );
  }
  return (
    <section aria-hidden className={styles.feed}>
      <GridSkeleton kind={variant} count={PAGE_SIZE} />
    </section>
  );
}

function GridSkeleton({ kind, count, preview = false }: { kind: FeedKind; count: number; preview?: boolean }) {
  const isLong = kind === "long";
  return (
    <ul
      className={`${styles.grid} ${isLong ? styles.gridLong : styles.gridShort}`}
      data-preview={preview ? "" : undefined}
    >
      {Array.from({ length: count }, (_, index) => (
        <li key={index} className={styles.card}>
          <div className={`thumb skeleton ${isLong ? "ratio-16x9" : "ratio-9x16"} ${styles.thumb}`} />
          <span className={`skeleton ${styles.titleSkeleton}`} />
          <span className={`skeleton ${styles.metaSkeleton}`} />
        </li>
      ))}
    </ul>
  );
}
