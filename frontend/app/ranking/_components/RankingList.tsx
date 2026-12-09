"use client";

import Link from "next/link";
import { useEffect, useState, type CSSProperties } from "react";
import RankingHead from "@/app/ranking/_components/RankingHead";
import RankingLinks from "@/app/ranking/_components/RankingLinks";
import styles from "@/app/ranking/_components/RankingList.module.css";
import type { Ranking, RankingTabs } from "@/app/ranking/_lib/types";
import Icon from "@/components/Icon";

/** 순위별 상세 카드를 다음 순위로 넘기는 간격 (10초) */
const ROTATION_INTERVAL_MS = 10_000;

/** 순위판에서 숫자와 키워드를 짙게 보일 순위(1~3위) */
const TOP_RANK = 3;

type RankingListProps = {
  /** 플랫폼 탭과 고른 플랫폼의 카테고리 탭 (GET /api/rankings/tabs?platform=). 카테고리가 없으면 빈 목록 */
  tabs: RankingTabs;
  /** 고른 플랫폼 slug */
  platform: string;
  /** 고른 카테고리 slug. 카테고리가 하나도 없으면 없다 */
  category?: string;
  /** 1~10위. 아직 수집 전이면 빈 배열 */
  rankings: Ranking[];
  /** 이 순위를 수집한 시각(GET /api/rankings의 collectedAt). 아직 수집 전이면 null이거나 없다 */
  collectedAt?: string | null;
};

// 와이어프레임: 플랫폼별 트렌드 순위
// /ranking/[platform]/[category]가 쓰고, 카테고리가 하나도 없으면 /ranking/[platform]도 쓴다.
// 순위별 상세 카드는 하나만 펼치고 ROTATION_INTERVAL_MS마다 다음 순위를 펼치므로 클라이언트 컴포넌트다.
// 카드는 높이가 부드럽게 바뀌며 접히고 펴진다. 펼친 카드의 화살표 왼쪽 고리(RotationRing)가 넘어가기까지 흐른 시간을 보인다.
// 모양은 공용 클래스(.tabs, .chip, .panel, .card)가 정하고, 배치는 RankingList.module.css에 있다.
export default function RankingList({
  tabs,
  platform,
  category,
  rankings,
  collectedAt,
}: RankingListProps) {
  return (
    <main className="page container">
      <RankingHead>
        {/* 수집 시각. 수집 전이면 글자 없이 자리만 남겨 탭 위치가 바뀌지 않게 한다(자리는 RankingHead가 남긴다). */}
        {collectedAt && (
          <time dateTime={collectedAt}>{formatCollectedAt(collectedAt)} 기준</time>
        )}
      </RankingHead>

      <nav aria-label="플랫폼">
        <ul className={`tabs ${styles.platforms}`}>
          {tabs.platforms.map((item) => {
            const selected = item.slug === platform;

            return (
              <li key={item.slug}>
                {/* 카테고리는 플랫폼마다 따로라서, 플랫폼을 바꾸면 그 플랫폼의 첫 카테고리로 간다(/ranking/[platform]이 보낸다). */}
                <Link
                  href={`/ranking/${item.slug}`}
                  aria-current={selected ? "page" : undefined}
                  className="tab"
                >
                  {item.label}
                </Link>
              </li>
            );
          })}
        </ul>
      </nav>

      <nav aria-label="카테고리">
        {/* 넓은 화면에서는 줄을 바꾸고, 좁은 화면에서는 한 줄로 두고 좌우로 민다. */}
        <ul className={`chip-scroll ${styles.categories}`}>
          {tabs.categories.map((item) => {
            const selected = item.slug === category;

            return (
              <li key={item.id}>
                {/* 'AI'처럼 짧은 영문 항목도 한글 항목과 같은 크기로 보이게 한다. */}
                {/* 높이는 .chip이 고정하고, 최소 너비는 가장 짧은 한글 항목(반려동물) 정도로 둔다(.category). */}
                <Link
                  href={`/ranking/${platform}/${item.slug}`}
                  aria-current={selected ? "page" : undefined}
                  className={`chip ${styles.category}`}
                >
                  {item.title}
                </Link>
              </li>
            );
          })}
        </ul>
      </nav>

      {tabs.categories.length === 0 ? (
        // 카테고리는 플랫폼마다 따로 있다. 하나도 없으면 아직 수집을 시작하지 않은 플랫폼이라 준비 중으로 알린다(Threads·X)
        <div className={`panel empty ${styles.empty}`}>
          <Icon name="trend" size={28} />
          <p className="empty-title">이 플랫폼의 순위는 준비 중입니다.</p>
          <p>수집을 시작하면 이 자리에 순위를 보여 드려요.</p>
        </div>
      ) : rankings.length === 0 ? (
        <div className={`panel empty ${styles.empty}`}>
          <Icon name="trend" size={28} />
          <p className="empty-title">아직 수집한 순위가 없습니다.</p>
          <p>수집이 끝나면 이 자리에 1위부터 10위까지 보여 드려요.</p>
        </div>
      ) : (
        // 플랫폼·카테고리를 바꾸면 1위 카드부터 다시 펼친다.
        <RankingSections key={`${platform}/${category}`} rankings={rankings} />
      )}
    </main>
  );
}

/** 2026-11-23T12:04:14 → 2026-11-23 12:04:14. 시간대 없는 시각이라 Date로 바꾸지 않고 글자만 바꾼다 */
function formatCollectedAt(value: string): string {
  return value.slice(0, 19).replace("T", " ");
}

function RankingSections({ rankings }: { rankings: Ranking[] }) {
  // 펼친 카드의 순서(0부터). 카드는 한 번에 하나만 펼친다.
  const [openIndex, setOpenIndex] = useState(0);
  // 카드 위에 마우스가 있거나 키보드 포커스가 카드 안에 있으면 넘기지 않는다(읽거나 누르는 중에 접히지 않게).
  const [hovered, setHovered] = useState(false);
  const [keyboardFocused, setKeyboardFocused] = useState(false);
  const paused = hovered || keyboardFocused;

  // 펼친 카드가 바뀔 때마다(자동으로든 눌러서든) 10초를 새로 센다. 마지막 순위 다음은 1위로 돌아간다.
  useEffect(() => {
    if (paused || rankings.length < 2) {
      return;
    }
    const timer = setTimeout(
      () => setOpenIndex((index) => (index + 1) % rankings.length),
      ROTATION_INTERVAL_MS,
    );
    return () => clearTimeout(timer);
  }, [openIndex, paused, rankings.length]);

  // 순위판은 두 단이다. 위에서 아래로 채워 왼쪽 단에 앞 절반(1~5위), 오른쪽 단에 나머지(6~10위)가 온다.
  const boardRows = Math.ceil(rankings.length / 2);

  return (
    <>
      <section className={styles.boardSection}>
        <h2 className="sr-only">순위</h2>
        {/* 단마다 몇 줄인지는 순위 개수로 정해지므로 CSS 변수로 넘긴다. */}
        <ol className={`panel ${styles.board}`} style={{ "--board-rows": boardRows } as CSSProperties}>
          {rankings.map((ranking, index) => (
            <li
              key={ranking.id}
              className={styles.boardItem}
              data-top={ranking.rank <= TOP_RANK ? "" : undefined}
              // 각 단의 마지막 줄에는 아래 구분선을 긋지 않는다.
              data-last={(index + 1) % boardRows === 0 || index === rankings.length - 1 ? "" : undefined}
            >
              <span className={`rank ${styles.boardRank}`}>{ranking.rank}</span>
              <span className={`truncate ${styles.boardKeyword}`}>{ranking.keyword}</span>
            </li>
          ))}
        </ol>
      </section>

      <section
        onMouseEnter={() => setHovered(true)}
        onMouseLeave={() => setHovered(false)}
        // 마우스로 누른 포커스는 멈추지 않고, 키보드(Tab)로 옮긴 포커스(:focus-visible)만 멈춘다.
        onFocus={(event) => setKeyboardFocused(event.target.matches(":focus-visible"))}
        onBlur={(event) => {
          if (!event.currentTarget.contains(event.relatedTarget)) {
            setKeyboardFocused(false);
          }
        }}
        className={styles.cards}
      >
        <h2 className="sr-only">순위별 상세</h2>
        {/* TODO: 차트 안에 채팅 들어감 */}
        {rankings.map((ranking, index) => {
          // 펼친 카드는 관련 링크까지, 접힌 카드는 순위와 키워드만 보여 준다.
          const open = index === openIndex;
          const bodyId = `ranking-detail-${ranking.id}`;

          return (
            // <details>는 접힌 내용을 바로 감춰서 높이 전환을 걸 수 없다. 버튼(aria-expanded) + 높이가 바뀌는 상자(.body)로 만든다.
            <article key={ranking.id} className={`card ${styles.card}`} data-open={open ? "" : undefined}>
              <button
                type="button"
                aria-expanded={open}
                aria-controls={bodyId}
                // 누른 카드를 펼치고 나머지를 접는다. 펼친 카드를 다시 눌러도 접지 않는다(항상 하나는 펼쳐 둔다).
                onClick={() => setOpenIndex(index)}
                className={styles.summary}
              >
                <span className={styles.head}>
                  <span className={`rank ${styles.cardRank}`} data-top={ranking.rank <= TOP_RANK ? "" : undefined}>
                    {ranking.rank}
                  </span>
                  <span className={styles.keyword}>{ranking.keyword}</span>
                  {/* 넘길 순위가 있을 때만, 펼친 카드에만 보인다. 멈춘 동안에는 빈 고리다. */}
                  {open && rankings.length > 1 && <RotationRing running={!paused} />}
                  <span aria-hidden className={styles.toggle}>
                    <Icon name={open ? "chevron-up" : "chevron-down"} />
                  </span>
                </span>
              </button>

              <div id={bodyId} className={styles.body}>
                <div className={styles.bodyInner}>
                  {/* '관련 링크' 제목은 더보기·뒤로가기와 한 줄에 놓여서 RankingLinks가 그린다. */}
                  {ranking.links.length > 0 && (
                    <div className={styles.links}>
                      <RankingLinks links={ranking.links} />
                    </div>
                  )}
                </div>
              </div>
            </article>
          );
        })}
      </section>
    </>
  );
}

/**
 * 펼친 카드가 다음 순위로 넘어가기까지 흐른 시간을 차오르는 고리로 보인다(ROTATION_INTERVAL_MS에 한 바퀴).
 * 카드가 바뀌거나 멈췄다 다시 가면 타이머가 처음부터 다시 세므로, 고리도 그때마다 새로 그려 처음부터 차오른다.
 * running이 false(마우스가 올라가 있거나 키보드로 보는 중)면 빈 고리만 보인다.
 */
function RotationRing({ running }: { running: boolean }) {
  return (
    <svg className={styles.ring} viewBox="0 0 20 20" width={20} height={20} aria-hidden="true" focusable="false">
      <circle className={styles.ringTrack} cx="10" cy="10" r="8" />
      {running && (
        <circle
          className={styles.ringProgress}
          cx="10"
          cy="10"
          r="8"
          pathLength={1}
          // 한 바퀴 도는 시간은 넘김 간격과 같아야 해서 상수에서 넘긴다
          style={{ animationDuration: `${ROTATION_INTERVAL_MS}ms` }}
        />
      )}
    </svg>
  );
}
