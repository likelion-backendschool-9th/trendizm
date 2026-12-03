"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { createContext, use, useOptimistic, useTransition, type ReactNode } from "react";
import {
  MEME_SITES,
  MEME_SORTS,
  recentsHref,
  type MemeSite,
  type MemeSort,
} from "@/app/lookup/recents/_lib/types";
import styles from "@/app/lookup/recents/page.module.css";

// 사이트와 정렬 고르기. 바꾸면 첫 페이지부터 다시 보여 준다.
// 새 목록이 올 때까지도 방금 고른 값을 보이고, 그사이 다른 하나를 바꿔도 먼저 고른 값이 유지된다.
// 사이트는 화면 제목 옆, 정렬은 목록 위로 떨어져 있어서 고른 값을 context로 같이 쓴다.

type Filter = { site: MemeSite; sort: MemeSort };

type FilterContextValue = {
  /** 이동하는 중인 값. 이동이 끝나면 null이고, 그때는 주소에서 읽은 값을 쓴다 */
  pending: Filter | null;
  change: (next: Filter) => void;
};

const FilterContext = createContext<FilterContextValue | null>(null);

export function RecentsFilterProvider({ children }: { children: ReactNode }) {
  const router = useRouter();
  const [, startTransition] = useTransition();
  const [pending, setPending] = useOptimistic<Filter | null>(null);

  function change(next: Filter) {
    startTransition(() => {
      setPending(next);
      router.push(recentsHref(next.site, next.sort), { scroll: false });
    });
  }

  return <FilterContext value={{ pending, change }}>{children}</FilterContext>;
}

function useFilter(current: Filter) {
  const context = use(FilterContext);
  if (!context) {
    throw new Error("RecentsFilterProvider 안에서 써야 합니다.");
  }
  return { ...(context.pending ?? current), change: context.change };
}

/** site와 sort는 주소에서 읽은 값 */
export function SiteSelect(current: Filter) {
  const { site, sort, change } = useFilter(current);

  return (
    <select
      className={`select select-sm ${styles.siteFilter}`}
      aria-label="사이트"
      value={site}
      onChange={(event) => change({ site: event.target.value as MemeSite, sort })}
    >
      {MEME_SITES.map((option) => (
        <option key={option.slug} value={option.slug}>
          {option.label}
        </option>
      ))}
    </select>
  );
}

/** site와 sort는 주소에서 읽은 값 */
export function SortLinks(current: Filter) {
  const { site, sort, change } = useFilter(current);

  return (
    <div className="segmented" role="group" aria-label="정렬">
      {MEME_SORTS.map(({ slug, label }) => (
        <Link
          key={slug}
          href={recentsHref(site, slug)}
          className="segment"
          aria-current={slug === sort ? "true" : undefined}
          // 새 탭으로 열 때는 불리지 않고 링크 그대로 열린다
          onNavigate={(event) => {
            event.preventDefault();
            change({ site, sort: slug });
          }}
        >
          {label}
        </Link>
      ))}
    </div>
  );
}
