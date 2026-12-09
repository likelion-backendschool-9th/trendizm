import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import AdminPage from "@/app/admin/components/AdminPage";
import AccuseList from "@/app/admin/accuses/_components/AccuseList";
import AutoHideSetting from "@/app/admin/accuses/_components/AutoHideSetting";
import styles from "@/app/admin/accuses/_components/Accuses.module.css";
import { PERIODS, TABS, type AccuseStatus } from "@/app/admin/accuses/_lib/types";
import { toApiPage } from "@/lib/api/types";

const STATUSES: { slug: AccuseStatus; label: string }[] = [
  { slug: "open", label: "처리 대기" },
  { slug: "closed", label: "처리됨" },
];

/** 같은 이름을 여러 번 쓴 주소(?page=1&page=2)면 배열로 온다. 첫 번째 값을 쓴다 */
const first = (value: string | string[] | undefined) => (Array.isArray(value) ? value[0] : value);

type Props = PageProps<"/admin/accuses">;

export const metadata: Metadata = {
  title: "신고 내역 · 관리자",
};

// 관리자 · 신고 내역 (admin/accuses). 와이어프레임에는 없고 이슈 #100으로 만든다.
// 밈·아이템·평점에 들어온 신고를 한곳에서 보고 처리한다. 신고 누적 알림(NotificationBell)도 이 화면으로 온다.
export default function AdminAccusesPage({ searchParams }: Props) {
  return (
    <AdminPage
      title="신고 내역"
      current="신고 내역"
      description="신고가 들어온 게시물과 댓글을 확인하고 처리합니다. 처리하면 그 대상의 대기 신고가 모두 닫힙니다."
    >
      {/* searchParams는 요청이 와야 알 수 있어서 읽는 부분을 Suspense로 감싼다 */}
      <Suspense fallback={<p className="empty">불러오는 중...</p>}>
        <AccuseSection searchParams={searchParams} />
      </Suspense>
    </AdminPage>
  );
}

// 탭(게시물·댓글), 종류 필터, 처리 대기·처리됨 전환과 신고 목록.
// 고른 값은 주소(?tab=&filter=&status=&days=&page=)에 둬서 새로고침·뒤로 가기에도 유지된다. 없는 값이면 첫 번째 것으로 본다.
async function AccuseSection({ searchParams }: Pick<Props, "searchParams">) {
  const params = await searchParams;
  const tab = TABS.find((option) => option.slug === first(params.tab)) ?? TABS[0];
  const filter = tab.filters.find((option) => option.slug === first(params.filter)) ?? tab.filters[0];
  const status = STATUSES.find((option) => option.slug === first(params.status))?.slug ?? "open";
  const { days } = PERIODS.find((option) => String(option.days) === first(params.days)) ?? PERIODS[0];
  const page = toApiPage(first(params.page));
  // 신고 알림에서 왔으면 그 알림 id(NotificationBell). 목록 key에 넣어, 같은 탭·필터를 보던 중에 알림을 눌러도 다시 불러온다
  const notification = first(params.notification) ?? "";

  // 탭·필터·상태를 바꾸면 첫 페이지부터 본다
  const href = (next: { tab?: string; filter?: string; status?: AccuseStatus; days?: number }) =>
    `/admin/accuses?${new URLSearchParams({
      tab: next.tab ?? tab.slug,
      filter: next.tab ? "all" : (next.filter ?? filter.slug),
      status: next.status ?? status,
      days: String(next.days ?? days),
    })}`;
  const types = filter.types.join(",");

  return (
    <>
      <AutoHideSetting />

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
        key={`${types}|${status}|${days}|${page}|${notification}`}
        types={types}
        status={status}
        days={days}
        page={page}
        firstPageHref={href({})}
      />
    </>
  );
}
