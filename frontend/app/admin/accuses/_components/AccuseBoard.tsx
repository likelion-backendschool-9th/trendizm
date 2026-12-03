"use client";

import Link from "next/link";
import { useSearchParams } from "next/navigation";
import AccuseList from "@/app/admin/accuses/_components/AccuseList";
import styles from "@/app/admin/accuses/_components/Accuses.module.css";
import { PERIODS, TABS, type AccuseStatus } from "@/app/admin/accuses/_lib/types";
import { toApiPage } from "@/lib/api/types";

const STATUSES: { slug: AccuseStatus; label: string }[] = [
  { slug: "open", label: "처리 대기" },
  { slug: "closed", label: "처리됨" },
];

// 신고 내역의 탭(게시물·댓글), 종류 필터, 처리 대기·처리됨 전환.
// 고른 값은 주소(?tab=&filter=&status=&days=&page=)에 둬서 새로고침·뒤로 가기에도 유지된다. 없는 값이면 첫 번째 것으로 본다.
export default function AccuseBoard() {
  const params = useSearchParams();
  const tab = TABS.find((option) => option.slug === params.get("tab")) ?? TABS[0];
  const filter = tab.filters.find((option) => option.slug === params.get("filter")) ?? tab.filters[0];
  const status = STATUSES.find((option) => option.slug === params.get("status"))?.slug ?? "open";
  const { days } = PERIODS.find((option) => String(option.days) === params.get("days")) ?? PERIODS[0];
  const page = toApiPage(params.get("page"));

  // 탭·필터·상태를 바꾸면 첫 페이지부터 본다
  const href = (next: { tab?: string; filter?: string; status?: AccuseStatus; days?: number }) =>
    `?${new URLSearchParams({
      tab: next.tab ?? tab.slug,
      filter: next.tab ? "all" : (next.filter ?? filter.slug),
      status: next.status ?? status,
      days: String(next.days ?? days),
    })}`;
  const types = filter.types.join(",");

  return (
    <>
      <nav aria-label="신고 대상" className="tabs">
        {TABS.map((option) => (
          <Link
            key={option.slug}
            href={href({ tab: option.slug })}
            aria-current={option === tab ? "page" : undefined}
            className="tab"
          >
            {option.label}
          </Link>
        ))}
      </nav>

      <div className={styles.toolbar}>
        <nav aria-label="대상 종류" className="chip-group">
          {tab.filters.map((option) => (
            <Link
              key={option.slug}
              href={href({ filter: option.slug })}
              aria-current={option === filter ? "true" : undefined}
              className="chip"
            >
              {option.label}
            </Link>
          ))}
        </nav>
        <nav aria-label="처리 상태" className="segmented">
          {STATUSES.map((option) => (
            <Link
              key={option.slug}
              href={href({ status: option.slug })}
              aria-current={option.slug === status ? "true" : undefined}
              className="segment"
            >
              {option.label}
            </Link>
          ))}
        </nav>
      </div>

      {status === "closed" && (
        <nav aria-label="처리한 기간" className={`chip-group ${styles.periods}`}>
          {PERIODS.map((option) => (
            <Link
              key={option.days}
              href={href({ days: option.days })}
              aria-current={option.days === days ? "true" : undefined}
              className="chip"
            >
              {option.label}
            </Link>
          ))}
        </nav>
      )}

      {/* 조건이 바뀌면 목록·처리 표시·펼친 신고를 처음 상태로 되돌린다 */}
      <AccuseList
        key={`${types}|${status}|${days}|${page}`}
        types={types}
        status={status}
        days={days}
        page={page}
        firstPageHref={href({})}
      />
    </>
  );
}
