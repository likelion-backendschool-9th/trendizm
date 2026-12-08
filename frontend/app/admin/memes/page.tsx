import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { adminLoadError } from "@/app/admin/components/AdminLoadError";
import AdminPage from "@/app/admin/components/AdminPage";
import {
  AdminFilters,
  AdminHeading,
  AdminNote,
  AdminSearch,
  AdminStack,
  AdminStats,
  AdminToolbar,
} from "@/app/admin/components/AdminParts";
import { formatCount } from "@/app/admin/_lib/format";
import { firstParam } from "@/app/admin/_lib/params";
import MemeTable from "@/app/admin/memes/_components/MemeTable";
import type { AdminMeme, AdminMemeStats } from "@/app/admin/memes/_lib/types";
import { serverFetch } from "@/lib/api/server";
import { toApiPage, type PageResponse } from "@/lib/api/types";

// 와이어프레임: 관리자 · 밈 등록 관리 (admin/memes)

const PATH = "/admin/memes";
const PAGE_SIZE = 10;
/** API가 받는 검색어 길이 */
const MAX_KEYWORD_LENGTH = 500;

/**
 * 노출 상태 필터. 첫 번째가 기본값이다. 경고 문서는 사용자에게 보이므로 공개 중에 들어간다.
 * AI 확인 필요: AI가 부적절하다고 표시했고 관리자가 아직 확인하지 않은 문서(#60 4번). 숨기거나 경고를 걸거나 "AI 표시 지우기"를 하면 빠진다
 */
const STATUSES = [
  { slug: "all", label: "전체" },
  { slug: "visible", label: "공개 중" },
  { slug: "hidden", label: "숨김" },
  { slug: "ai", label: "AI 확인 필요" },
];

type Props = PageProps<"/admin/memes">;

export const metadata: Metadata = {
  title: "밈 등록 관리 · 관리자",
};

export default function AdminMemesPage({ searchParams }: Props) {
  return (
    <AdminPage
      title="밈 등록 관리"
      current="밈 등록 관리"
      description="검색된 단어와 원문 링크, 등록된 의견을 확인하고 노출 상태를 관리합니다."
    >
      <AdminHeading>밈 등록 현황</AdminHeading>
      {/* searchParams는 요청이 와야 알 수 있어서 읽는 부분을 Suspense로 감싼다 */}
      <Suspense fallback={<p className="empty">불러오는 중...</p>}>
        <MemeSection searchParams={searchParams} />
      </Suspense>
      <AdminNote>
        의견 1개 이상인 문서는 별도 승인 없이 등록 · 관리자는 노출 상태와 내용을 관리
      </AdminNote>
    </AdminPage>
  );
}

// 현황 숫자, 필터·검색, 목록. 조건은 주소(?status=&q=&page=)에 둬서 새로고침·뒤로 가기에도 유지된다.
async function MemeSection({ searchParams }: Pick<Props, "searchParams">) {
  const params = await searchParams;
  const status = STATUSES.find((option) => option.slug === firstParam(params.status)) ?? STATUSES[0];
  const keyword = firstParam(params.q)?.trim() ?? "";
  const page = toApiPage(firstParam(params.page));
  const query = new URLSearchParams({ status: status.slug, q: keyword, page: String(page), size: String(PAGE_SIZE) });

  let stats: AdminMemeStats;
  let memes: PageResponse<AdminMeme>;
  try {
    [stats, memes] = await Promise.all([
      serverFetch<AdminMemeStats>("/api/admin/memes/stats", { withAuth: true }),
      serverFetch<PageResponse<AdminMeme>>(`/api/admin/memes?${query}`, { withAuth: true }),
    ]);
  } catch (error) {
    return adminLoadError(error, PATH);
  }

  // 상태를 바꾸면 검색어는 두고 첫 페이지부터 본다
  const statusHref = (slug: string) =>
    `${PATH}?${new URLSearchParams({ status: slug, ...(keyword && { q: keyword }) })}`;

  return (
    <AdminStack>
      <AdminStats
        stats={[
          { label: "전체 밈", value: formatCount(stats.total) },
          { label: "공개 중", value: formatCount(stats.visible) },
          { label: "숨김", value: formatCount(stats.hidden) },
          { label: "AI 확인 필요", value: formatCount(stats.aiToCheck) },
        ]}
      />
      <AdminToolbar>
        <AdminFilters
          label="노출 상태"
          filters={STATUSES.map(({ slug, label }) => ({
            label,
            href: statusHref(slug),
            current: slug === status.slug,
          }))}
        />
        <AdminSearch
          placeholder="단어 또는 원문 URL 검색"
          name="q"
          action={PATH}
          defaultValue={keyword}
          hidden={{ status: status.slug }}
          maxLength={MAX_KEYWORD_LENGTH}
        />
      </AdminToolbar>
      <MemeTable
        // 조건이 바뀌면 고른 문서와 안내를 처음 상태로 되돌린다
        key={query.toString()}
        memes={memes}
        empty={
          <div className="empty">
            <p className="empty-title">
              {page > 0 && memes.totalElements > 0
                ? "이 페이지에는 문서가 없어요"
                : status.slug === "ai" && !keyword
                  ? "AI가 표시한 문서가 없어요"
                  : "조건에 맞는 문서가 없어요"}
            </p>
            {(page > 0 || keyword) && (
              <Link href={page > 0 ? statusHref(status.slug) : PATH} className="btn btn-secondary btn-sm">
                {page > 0 ? "첫 페이지로" : "조건 지우기"}
              </Link>
            )}
          </div>
        }
      />
    </AdminStack>
  );
}
