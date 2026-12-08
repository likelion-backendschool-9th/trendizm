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
import QuestionTable from "@/app/admin/items/_components/QuestionTable";
import type { AdminItemQuestion, AdminItemStats } from "@/app/admin/items/_lib/types";
import { ITEM_CATEGORIES } from "@/app/item/_lib/categories";
import { serverFetch } from "@/lib/api/server";
import { toApiPage, type PageResponse } from "@/lib/api/types";

// 와이어프레임: 관리자 · 트렌드 아이템 관리 (admin/items)

const PATH = "/admin/items";
const PAGE_SIZE = 10;
/** API가 받는 검색어 길이 */
const MAX_KEYWORD_LENGTH = 100;

/** 노출 상태 필터. 첫 번째가 기본값이다. 신고 접수는 처리 대기 신고가 있는 글만 본다(현황의 신고 접수와 같은 글) */
const STATUSES = [
  { slug: "all", label: "전체" },
  { slug: "public", label: "게시 중" },
  { slug: "hidden", label: "숨김" },
  { slug: "accused", label: "신고 접수" },
];

/** 카테고리 필터. 첫 번째(빈 slug)가 전체다. 대분류는 사용자 화면과 같은 목록(item/_lib/categories)을 쓴다 */
const CATEGORY_FILTERS = [
  { slug: "", label: "전체" },
  ...ITEM_CATEGORIES.map(({ slug, name }) => ({ slug, label: name })),
];

type Props = PageProps<"/admin/items">;

export const metadata: Metadata = {
  title: "트렌드 아이템 · 관리자",
};

export default function AdminItemsPage({ searchParams }: Props) {
  return (
    <AdminPage
      title="트렌드 아이템 관리"
      current="트렌드 아이템 관리"
      description="아이템 게시글과 신고 내역을 확인하고 노출 상태를 관리합니다."
    >
      <AdminHeading>트렌드 아이템 게시글</AdminHeading>
      {/* searchParams는 요청이 와야 알 수 있어서 읽는 부분을 Suspense로 감싼다 */}
      <Suspense fallback={<p className="empty">불러오는 중...</p>}>
        <QuestionSection searchParams={searchParams} />
      </Suspense>
      <AdminNote>
        신고는 처리 대기 중인 건수 · 추천 아이템과 댓글의 신고는 신고 내역에서 처리
      </AdminNote>
    </AdminPage>
  );
}

// 현황 숫자, 필터·검색, 목록. 조건은 주소(?status=&category=&q=&page=)에 둬서 새로고침·뒤로 가기에도 유지된다.
async function QuestionSection({ searchParams }: Pick<Props, "searchParams">) {
  const params = await searchParams;
  const status = STATUSES.find((option) => option.slug === firstParam(params.status)) ?? STATUSES[0];
  const category = CATEGORY_FILTERS.find((option) => option.slug === firstParam(params.category)) ?? CATEGORY_FILTERS[0];
  const keyword = firstParam(params.q)?.trim() ?? "";
  const page = toApiPage(firstParam(params.page));
  const query = new URLSearchParams({
    status: status.slug,
    category: category.slug,
    q: keyword,
    page: String(page),
    size: String(PAGE_SIZE),
  });

  let stats: AdminItemStats;
  let questions: PageResponse<AdminItemQuestion>;
  try {
    [stats, questions] = await Promise.all([
      serverFetch<AdminItemStats>("/api/admin/items/stats", { withAuth: true }),
      serverFetch<PageResponse<AdminItemQuestion>>(`/api/admin/items/questions?${query}`, { withAuth: true }),
    ]);
  } catch (error) {
    return adminLoadError(error, PATH);
  }

  // 조건을 바꾸면 나머지 조건과 검색어는 두고 첫 페이지부터 본다
  const href = (next: { status?: string; category?: string }) => {
    const nextStatus = next.status ?? status.slug;
    const nextCategory = next.category ?? category.slug;
    return `${PATH}?${new URLSearchParams({
      status: nextStatus,
      ...(nextCategory && { category: nextCategory }),
      ...(keyword && { q: keyword }),
    })}`;
  };

  return (
    <AdminStack>
      <AdminStats
        stats={[
          { label: "전체 게시글", value: formatCount(stats.total) },
          { label: "신고 접수", value: formatCount(stats.accused) },
          { label: "숨김", value: formatCount(stats.hidden) },
        ]}
      />
      <AdminToolbar>
        <AdminFilters
          label="상태"
          filters={STATUSES.map(({ slug, label }) => ({
            label,
            href: href({ status: slug }),
            current: slug === status.slug,
          }))}
        />
        <AdminFilters
          label="카테고리"
          filters={CATEGORY_FILTERS.map(({ slug, label }) => ({
            label,
            href: href({ category: slug }),
            current: slug === category.slug,
          }))}
        />
        <AdminSearch
          placeholder="게시글 제목 검색"
          name="q"
          action={PATH}
          defaultValue={keyword}
          hidden={{ status: status.slug, ...(category.slug && { category: category.slug }) }}
          maxLength={MAX_KEYWORD_LENGTH}
        />
      </AdminToolbar>
      <QuestionTable
        // 조건이 바뀌면 고른 글과 안내를 처음 상태로 되돌린다
        key={query.toString()}
        questions={questions}
        empty={
          <div className="empty">
            <p className="empty-title">
              {page > 0 && questions.totalElements > 0 ? "이 페이지에는 게시글이 없어요" : "조건에 맞는 게시글이 없어요"}
            </p>
            {(page > 0 || keyword || category.slug || status.slug !== STATUSES[0].slug) && (
              <Link href={page > 0 ? href({}) : PATH} className="btn btn-secondary btn-sm">
                {page > 0 ? "첫 페이지로" : "조건 지우기"}
              </Link>
            )}
          </div>
        }
      />
    </AdminStack>
  );
}
