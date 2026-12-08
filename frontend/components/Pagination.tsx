"use client";

import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { Suspense, type ReactNode } from "react";
import Icon from "@/components/Icon";

/** 모양. a: styles/components.css의 .pagination, b: styles/components-b.css의 .b-pager */
type PaginationVariant = "a" | "b";

type PaginationClassNames = { nav: string; item: string };

const VARIANT_CLASSES: Record<PaginationVariant, PaginationClassNames> = {
  a: { nav: "pagination", item: "pagination-item" },
  b: { nav: "b-pager", item: "b-pager-item" },
};

type PaginationProps = {
  // 1부터 시작하는 현재 페이지
  currentPage: number;
  totalPages: number;
  /** 기본은 a(.pagination)다 */
  variant?: PaginationVariant;
  /** 한 화면만 다른 모양일 때(포인트 내역) 그 화면의 CSS Module 클래스를 넘긴다 */
  classNames?: PaginationClassNames;
  /**
   * 페이지 번호 링크에 꼭 넣을 쿼리. 지금 주소에 같은 키가 있으면 이 값으로 바꾼다.
   * 예: 주소에 문서 id가 없어도 지금 보는 문서의 다음 페이지로 가게 { meme: "3" }
   */
  params?: Record<string, string>;
  /** 페이지 번호를 넣을 쿼리 이름. 한 화면에 목록이 둘이면 서로 다른 이름을 쓴다. 기본은 page */
  pageKey?: string;
};

// 한 번에 이어서 보여 줄 페이지 번호 개수
const WINDOW_SIZE = 5;

// 공용 페이지네이션. 예: ‹ 1 2 3 4 5 … 10 ›
// 모양은 화면에 맞춰 variant로 고른다(기본은 .pagination, .pagination-item).
// 지금 주소의 다른 쿼리(정렬·필터·검색어)는 그대로 두고 page만 바꾼 링크로 이동한다.
// TODO: 각 페이지에서 searchParams의 page 값을 읽어 목록을 바꾸도록 연결
export default function Pagination(props: PaginationProps) {
  // 미리 만들어 둔 HTML에서는 쿼리를 알 수 없어서, 먼저 page만 붙인 링크를 보여 준다.
  // 브라우저에서 실제 쿼리를 읽으면 다른 조건을 유지한 링크로 바뀐다.
  return (
    <Suspense fallback={<PaginationLinks {...props} query="" />}>
      <PaginationWithQuery {...props} />
    </Suspense>
  );
}

function PaginationWithQuery(props: PaginationProps) {
  const searchParams = useSearchParams();
  return <PaginationLinks {...props} query={searchParams.toString()} />;
}

function PaginationLinks({
  currentPage,
  totalPages,
  variant = "a",
  classNames,
  params,
  pageKey = "page",
  query: currentQuery,
}: PaginationProps & { query: string }) {
  if (totalPages < 1) {
    return null;
  }

  const query = params ? mergeQuery(currentQuery, params) : currentQuery;
  const classes = classNames ?? VARIANT_CLASSES[variant];

  // 현재 페이지가 가운데 오도록 번호 묶음을 정하고, 양 끝은 범위 안으로 맞춘다.
  const start = Math.max(
    1,
    Math.min(currentPage - Math.floor(WINDOW_SIZE / 2), totalPages - WINDOW_SIZE + 1),
  );
  const end = Math.min(totalPages, start + WINDOW_SIZE - 1);
  const pages = Array.from({ length: end - start + 1 }, (_, index) => start + index);

  return (
    <nav aria-label="페이지네이션" className={classes.nav}>
      <PageLink
        itemClass={classes.item}
        query={query}
        pageKey={pageKey}
        page={currentPage - 1}
        disabled={currentPage <= 1}
        label="이전 페이지"
      >
        <Icon name="chevron-left" size={16} strokeWidth={2} />
      </PageLink>

      {start > 1 && (
        <>
          <PageLink itemClass={classes.item} query={query} pageKey={pageKey} page={1}>
            1
          </PageLink>
          {start > 2 && <Gap itemClass={classes.item} />}
        </>
      )}
      {pages.map((page) => (
        <PageLink
          key={page}
          itemClass={classes.item}
          query={query}
          pageKey={pageKey}
          page={page}
          current={page === currentPage}
        >
          {page}
        </PageLink>
      ))}
      {end < totalPages && (
        <>
          {end < totalPages - 1 && <Gap itemClass={classes.item} />}
          <PageLink itemClass={classes.item} query={query} pageKey={pageKey} page={totalPages}>
            {totalPages}
          </PageLink>
        </>
      )}

      <PageLink
        itemClass={classes.item}
        query={query}
        pageKey={pageKey}
        page={currentPage + 1}
        disabled={currentPage >= totalPages}
        label="다음 페이지"
      >
        <Icon name="chevron-right" size={16} strokeWidth={2} />
      </PageLink>
    </nav>
  );
}

function mergeQuery(query: string, params: Record<string, string>) {
  const merged = new URLSearchParams(query);
  for (const [key, value] of Object.entries(params)) {
    merged.set(key, value);
  }
  return merged.toString();
}

// 지금 쿼리를 복사한 뒤 페이지 번호만 바꾼다. ?tag=a&tag=b처럼 반복되는 키도 유지된다.
function pageHref(query: string, page: number, pageKey: string) {
  const params = new URLSearchParams(query);
  params.set(pageKey, String(page));
  return `?${params}`;
}

function PageLink({
  itemClass,
  query,
  pageKey,
  page,
  current = false,
  disabled = false,
  label,
  children,
}: {
  itemClass: string;
  // 지금 주소의 쿼리 문자열 (? 없이)
  query: string;
  pageKey: string;
  page: number;
  current?: boolean;
  disabled?: boolean;
  // 화살표처럼 글자만으로 뜻이 안 보일 때 스크린리더용 이름
  label?: string;
  children: ReactNode;
}) {
  // 첫 페이지의 '이전', 마지막 페이지의 '다음'은 누를 수 없게 글자만 둔다.
  if (disabled) {
    return (
      <span aria-label={label} aria-disabled className={itemClass}>
        {children}
      </span>
    );
  }

  return (
    <Link
      href={pageHref(query, page, pageKey)}
      aria-label={label}
      aria-current={current ? "page" : undefined}
      className={itemClass}
    >
      {children}
    </Link>
  );
}

function Gap({ itemClass }: { itemClass: string }) {
  return (
    <span aria-hidden className={itemClass}>
      …
    </span>
  );
}
