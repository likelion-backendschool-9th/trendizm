import Link from "next/link";
import { redirect } from "next/navigation";
import { Suspense } from "react";
import AdminPage from "@/app/admin/_components/AdminPage";
import {
  AdminFilters,
  AdminHeading,
  AdminNote,
  AdminSearch,
  AdminStack,
  AdminStats,
  AdminToolbar,
} from "@/app/admin/_components/AdminParts";
import MemeTable from "@/app/admin/memes/_components/MemeTable";
import type { AdminMeme, AdminMemeStats } from "@/app/admin/memes/_lib/types";
import { serverFetch } from "@/lib/api/server";
import { ApiError, toApiPage, toUiPage, type PageResponse } from "@/lib/api/types";

// 와이어프레임: 관리자 · 밈 등록 관리 (admin/memes)

const PATH = "/admin/memes";
const PAGE_SIZE = 10;
/** API가 받는 검색어 길이 */
const MAX_KEYWORD_LENGTH = 500;

/** 노출 상태 필터. 첫 번째가 기본값이다. 경고 문서는 사용자에게 보이므로 공개 중에 들어간다 */
const STATUSES = [
  { slug: "all", label: "전체" },
  { slug: "visible", label: "공개 중" },
  { slug: "hidden", label: "숨김" },
];

/** 같은 이름을 여러 번 쓴 주소(?page=1&page=2)면 배열로 온다. 첫 번째 값을 쓴다 */
const first = (value: string | string[] | undefined) => (Array.isArray(value) ? value[0] : value);

type Props = PageProps<"/admin/memes">;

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
  const status = STATUSES.find((option) => option.slug === first(params.status)) ?? STATUSES[0];
  const keyword = first(params.q)?.trim() ?? "";
  const page = toApiPage(first(params.page));
  const query = new URLSearchParams({ status: status.slug, q: keyword, page: String(page), size: String(PAGE_SIZE) });

  let stats: AdminMemeStats;
  let memes: PageResponse<AdminMeme>;
  try {
    [stats, memes] = await Promise.all([
      serverFetch<AdminMemeStats>("/api/admin/memes/stats", { withAuth: true }),
      serverFetch<PageResponse<AdminMeme>>(`/api/admin/memes?${query}`, { withAuth: true }),
    ]);
  } catch (error) {
    if (!(error instanceof ApiError) || error.status === 0 || error.status >= 500) {
      throw error; // app/error.tsx
    }
    if (error.status === 401) {
      const next = new URLSearchParams({ status: status.slug, q: keyword, page: String(toUiPage(page)) });
      // 쿠키는 있는데 토큰이 무효인 경우다. proxy.ts처럼 재발급을 먼저 시도한다(실패하면 로그인 화면으로 간다)
      redirect(`/api/auth/session?${new URLSearchParams({ next: `${PATH}?${next}` })}`);
    }
    return (
      <div role="alert" className="empty">
        <p className="empty-title">
          {error.status === 403 ? "관리자만 볼 수 있어요" : "목록을 불러오지 못했어요"}
        </p>
        <p>{error.status === 403 ? "관리자 계정으로 로그인해 주세요." : "검색어나 주소를 확인해 주세요."}</p>
        {error.status !== 403 && (
          <Link href={PATH} className="btn btn-secondary btn-sm">
            조건 지우기
          </Link>
        )}
      </div>
    );
  }

  // 상태를 바꾸면 검색어는 두고 첫 페이지부터 본다
  const statusHref = (slug: string) =>
    `${PATH}?${new URLSearchParams({ status: slug, ...(keyword && { q: keyword }) })}`;
  const count = (value: number) => value.toLocaleString("ko-KR");

  return (
    <AdminStack>
      <AdminStats
        stats={[
          { label: "전체 밈", value: count(stats.total) },
          { label: "공개 중", value: count(stats.visible) },
          { label: "숨김", value: count(stats.hidden) },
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
              {page > 0 && memes.totalElements > 0 ? "이 페이지에는 문서가 없어요" : "조건에 맞는 문서가 없어요"}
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
