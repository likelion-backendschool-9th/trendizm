import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { first, readPage, type SearchParams } from "@/app/lookup/_lib/searchParams";
import DocumentCard from "@/app/lookup/recents/_components/DocumentCard";
import { RecentsFilterProvider, SiteSelect, SortLinks } from "@/app/lookup/recents/_components/RecentsFilter";
import {
  MEME_SITES,
  MEME_SORTS,
  recentsHref,
  type MemeSite,
  type MemeSort,
  type MemeSummary,
} from "@/app/lookup/recents/_lib/types";
import styles from "@/app/lookup/recents/page.module.css";
import Pagination from "@/components/Pagination";
import { serverFetch } from "@/lib/api/server";
import { toUiPage, type PageResponse } from "@/lib/api/types";

// 와이어프레임: 밈 검색 - 리스트
// ?site=, ?sort=, ?page=로 거른다. 정해진 값이 아니면 기본값(전체 사이트, 최근 등록순, 첫 페이지)으로 본다.

const PAGE_SIZE = 10;

type Props = Pick<PageProps<"/lookup/recents">, "searchParams">;

export const metadata: Metadata = {
  title: "최근 등록된 문서 · 밈 검색",
};

// 제목은 바로 보이고, 주소의 쿼리를 읽는 사이트 선택과 백엔드를 기다리는 목록만 나중에 채운다.
export default function LookupRecentsPage({ searchParams }: Props) {
  return (
    <main className="page container">
      <RecentsFilterProvider>
        <header className="page-head">
          <div>
            <h1 className="page-title">최근 등록된 문서</h1>
            <p className="page-desc">
              모든 사용자가 검색한 단어와 사이트, 함께 나눈 의견을 모았어요.
              <br />
              (의견 1개 이상인 문서만 등록됩니다.)
            </p>
          </div>
          <Suspense
            fallback={
              <select className={`select select-sm ${styles.siteFilter}`} aria-label="사이트" disabled>
                <option>{MEME_SITES[0].label}</option>
              </select>
            }
          >
            <SiteFilter searchParams={searchParams} />
          </Suspense>
        </header>

        <Suspense fallback={<p className="empty">불러오는 중...</p>}>
          <RecentDocuments searchParams={searchParams} />
        </Suspense>
      </RecentsFilterProvider>
    </main>
  );
}

async function SiteFilter({ searchParams }: Props) {
  return <SiteSelect {...readFilter(await searchParams)} />;
}

async function RecentDocuments({ searchParams }: Props) {
  const query = await searchParams;
  const { site, sort } = readFilter(query);

  let documents = await fetchDocuments(site, sort, readPage(query));
  // 마지막보다 뒤 페이지를 열었으면 마지막 페이지를 보인다
  if (documents.content.length === 0 && documents.totalPages > 0) {
    documents = await fetchDocuments(site, sort, documents.totalPages - 1);
  }
  const total = documents.totalElements.toLocaleString("ko-KR");
  const start = documents.page * documents.size + 1;

  return (
    <>
      <section>
        <header className="section-head">
          <h2 className={styles.count}>
            최근 등록 문서 <span className="num">{total}</span>개
          </h2>
          <SortLinks site={site} sort={sort} />
        </header>

        {documents.content.length === 0 ? (
          <div className="empty">
            <p className="empty-title">{site === "all" ? "아직 등록된 문서가 없어요" : "이 사이트의 문서가 아직 없어요"}</p>
            {site !== "all" && (
              <Link href={recentsHref("all", sort)} className="btn btn-secondary">
                전체 사이트 보기
              </Link>
            )}
          </div>
        ) : (
          <div className={styles.list}>
            {documents.content.map((document) => (
              <DocumentCard key={document.id} document={document} />
            ))}
          </div>
        )}
      </section>

      {documents.content.length > 0 && (
        <>
          <p className={styles.range}>
            {start}–{start + documents.content.length - 1} / {total}개 항목
          </p>
          <Pagination currentPage={toUiPage(documents.page)} totalPages={documents.totalPages} />
        </>
      )}
    </>
  );
}

function readFilter(query: SearchParams): { site: MemeSite; sort: MemeSort } {
  return {
    site: (MEME_SITES.find((option) => option.slug === first(query.site)) ?? MEME_SITES[0]).slug,
    sort: (MEME_SORTS.find((option) => option.slug === first(query.sort)) ?? MEME_SORTS[0]).slug,
  };
}

function fetchDocuments(site: MemeSite, sort: MemeSort, page: number) {
  const query = new URLSearchParams({ site, sort, page: String(page), size: String(PAGE_SIZE) });
  return serverFetch<PageResponse<MemeSummary>>(`/api/lookup/memes?${query}`);
}
