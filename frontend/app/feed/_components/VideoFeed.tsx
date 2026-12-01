import Link from "next/link";
import type { CSSProperties } from "react";
import styles from "@/app/feed/_components/VideoFeed.module.css";
import Icon from "@/components/Icon";

export type FeedVideo = {
  id: number;
  title: string;
  platform: string;
  duration: string;
  // 채널, 조회수, 게시 시점 등을 · 로 이어 보여 준다.
  meta: string[];
};

type FeedKind = "long" | "short";

type VideoFeedProps = {
  // all: 숏폼 한 줄 + 롱폼 격자, long: 16:9 썸네일 4열, short: 세로형 썸네일 6열
  variant: "all" | FeedKind;
  keywords: string[];
  /** 롱폼 영상. all·long에서 쓴다 */
  longs?: FeedVideo[];
  /** 숏폼 영상. all·short에서 쓴다 */
  shorts?: FeedVideo[];
};

// 좁은 화면(태블릿 이하)에서 키워드를 몇 줄로 보일지. 넘치는 만큼은 좌우로 민다.
const NARROW_KEYWORD_ROWS = 3;

// 탭 순서: 전체 · 숏폼 · 롱폼
const TABS: { variant: VideoFeedProps["variant"]; label: string; href: string }[] = [
  { variant: "all", label: "전체", href: "/feed" },
  { variant: "short", label: "숏폼", href: "/feed/short" },
  { variant: "long", label: "롱폼", href: "/feed/long" },
];

const KIND_LABEL: Record<FeedKind, string> = { long: "롱폼", short: "숏폼" };

// 와이어프레임: 피드 (롱폼), 피드 (숏폼)
// /feed(전체), /feed/long, /feed/short가 함께 쓴다.
// 와이어프레임에 없던 것: 전체/숏폼/롱폼 전환(화면을 오갈 길이 없어서 제목 옆에 추가)과 전체 탭.
export default function VideoFeed({ variant, keywords, longs = [], shorts = [] }: VideoFeedProps) {
  return (
    <main className="page container">
      <section>
        <header className={`page-head ${styles.head}`}>
          <div className={styles.titleRow}>
            <h1 className="page-title">알고리즘 키워드</h1>
            <Link href="/mypage/clusters"
              // 로그인이 필요한 화면이라 미리 불러오지 않는다(누를 때 proxy.ts가 로그인을 확인하게)
              prefetch={false}
              aria-label="키워드 설정" className="btn btn-ghost btn-icon btn-pill">
              <Icon name="settings" />
            </Link>
          </div>
          <nav aria-label="영상 길이" className="segmented">
            {TABS.map((tab) => (
              <Link
                key={tab.variant}
                href={tab.href}
                aria-current={tab.variant === variant ? "page" : undefined}
                className="segment"
              >
                {tab.label}
              </Link>
            ))}
          </nav>
        </header>

        {/* 키워드 목록은 아래로 갈수록 흐려진다. */}
        {/* 줄 수는 화면 폭에 따라 바뀌므로 항목 순서가 아니라 목록 전체에 세로 그라데이션을 씌운다(.keywords의 mask). */}
        <div className={styles.keywords}>
          <ul
            className={styles.keywordList}
            // 좁은 화면에서 3줄에 맞춰 한 줄에 놓을 개수. 키워드 수로 정해지는 값이라 여기서 넘긴다
            style={{ "--keywords-per-row": Math.ceil(keywords.length / NARROW_KEYWORD_ROWS) } as CSSProperties}
          >
            {keywords.map((keyword) => (
              <li key={keyword} className={`chip ${styles.keyword}`}>
                {keyword}
              </li>
            ))}
          </ul>
        </div>
      </section>

      {variant === "all" ? (
        // 전체: 숏폼을 먼저 한 줄로, 그 아래 롱폼을 격자로 둔다. 갈래마다 제목과 그 탭으로 가는 링크를 둔다.
        <div className={styles.all}>
          {(["short", "long"] as const).map((kind) => (
            <section key={kind} aria-labelledby={`feed-${kind}`}>
              <header className="section-head">
                <h2 id={`feed-${kind}`} className="section-title">
                  {KIND_LABEL[kind]}
                </h2>
                <Link href={`/feed/${kind}`} className="section-more">
                  더 보기 <Icon name="chevron-right" size={14} strokeWidth={2} />
                </Link>
              </header>
              <VideoGrid kind={kind} videos={kind === "long" ? longs : shorts} preview />
            </section>
          ))}
        </div>
      ) : (
        <>
          <section aria-label={`${KIND_LABEL[variant]} 피드`} className={styles.feed}>
            <VideoGrid kind={variant} videos={variant === "long" ? longs : shorts} />
          </section>

          {/* TODO: '더보기'로 다음 10개 */}
          <div className={styles.more}>
            <button type="button" aria-label="더보기" className="btn btn-soft btn-pill">
              더보기
              <Icon name="chevron-down" size={16} strokeWidth={2} />
            </button>
          </div>
        </>
      )}
    </main>
  );
}

/** 영상 격자. preview면 전체 탭의 칸 크기를 쓰고 줄 수를 제한한다(숏폼 두 줄, 롱폼 네 줄) */
function VideoGrid({ kind, videos, preview = false }: { kind: FeedKind; videos: FeedVideo[]; preview?: boolean }) {
  const isLong = kind === "long";

  return (
    <ul
      className={`${styles.grid} ${isLong ? styles.gridLong : styles.gridShort}`}
      data-preview={preview ? "" : undefined}
    >
      {videos.map((video) => (
        <li key={video.id} className={styles.card}>
          <div className={`thumb ${isLong ? "ratio-16x9" : "ratio-9x16"} ${styles.thumb}`}>
            <span aria-hidden className={styles.play}>
              <Icon name="play" size={isLong ? 24 : 22} />
            </span>
            <span className={`thumb-label ${styles.platform}`}>{video.platform}</span>
            <span className={`thumb-label ${styles.duration}`}>{video.duration}</span>
          </div>
          <p className={`clamp-2 ${styles.title}`}>{video.title}</p>
          <p className={`meta ${styles.meta}`}>
            {video.meta.map((text) => (
              <span key={text}>{text}</span>
            ))}
          </p>
        </li>
      ))}
    </ul>
  );
}
