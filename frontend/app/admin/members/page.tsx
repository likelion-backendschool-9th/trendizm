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
import MemberTable from "@/app/admin/members/_components/MemberTable";
import type { AdminMember, AdminMemberStats } from "@/app/admin/members/_lib/types";
import { serverFetch } from "@/lib/api/server";
import { toApiPage, type PageResponse } from "@/lib/api/types";

// 와이어프레임: 관리자 · 회원 관리 (admin/members)
// 비밀번호와 민감 정보는 목록에 표시하지 않는다.

const PATH = "/admin/members";
const PAGE_SIZE = 10;
/** API가 받는 검색어 길이 */
const MAX_KEYWORD_LENGTH = 100;

/** 회원 상태 필터. 첫 번째가 기본값이다 */
const STATUSES = [
  { slug: "all", label: "전체" },
  { slug: "active", label: "활성" },
  { slug: "suspended", label: "이용 제한" },
];

type Props = PageProps<"/admin/members">;

export const metadata: Metadata = {
  title: "회원 관리 · 관리자",
};

export default function AdminMembersPage({ searchParams }: Props) {
  return (
    <AdminPage
      title="회원 관리"
      current="회원 관리"
      description="회원 계정과 활동 상태를 조회하고 이용 상태를 관리합니다."
    >
      <AdminHeading>회원 현황</AdminHeading>
      {/* searchParams는 요청이 와야 알 수 있어서 읽는 부분을 Suspense로 감싼다 */}
      <Suspense fallback={<p className="empty">불러오는 중...</p>}>
        <MemberSection searchParams={searchParams} />
      </Suspense>
      <AdminNote>비밀번호와 민감 정보는 목록에 표시하지 않음</AdminNote>
    </AdminPage>
  );
}

// 현황 숫자, 필터·검색, 목록. 조건은 주소(?status=&q=&page=)에 둬서 새로고침·뒤로 가기에도 유지된다.
async function MemberSection({ searchParams }: Pick<Props, "searchParams">) {
  const params = await searchParams;
  const status = STATUSES.find((option) => option.slug === firstParam(params.status)) ?? STATUSES[0];
  const keyword = firstParam(params.q)?.trim() ?? "";
  const page = toApiPage(firstParam(params.page));
  const query = new URLSearchParams({ status: status.slug, q: keyword, page: String(page), size: String(PAGE_SIZE) });

  let stats: AdminMemberStats;
  let members: PageResponse<AdminMember>;
  try {
    [stats, members] = await Promise.all([
      serverFetch<AdminMemberStats>("/api/admin/members/stats", { withAuth: true }),
      serverFetch<PageResponse<AdminMember>>(`/api/admin/members?${query}`, { withAuth: true }),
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
          { label: "전체 회원", value: formatCount(stats.total) },
          { label: "활성 회원", value: formatCount(stats.active) },
          { label: "이용 제한", value: formatCount(stats.suspended) },
        ]}
      />
      <AdminToolbar>
        <AdminFilters
          label="회원 상태"
          filters={STATUSES.map(({ slug, label }) => ({
            label,
            href: statusHref(slug),
            current: slug === status.slug,
          }))}
        />
        <AdminSearch
          placeholder="닉네임 또는 이메일 검색"
          name="q"
          action={PATH}
          defaultValue={keyword}
          hidden={{ status: status.slug }}
          maxLength={MAX_KEYWORD_LENGTH}
        />
      </AdminToolbar>
      <MemberTable
        // 조건이 바뀌면 고른 회원과 안내를 처음 상태로 되돌린다
        key={query.toString()}
        members={members}
        empty={
          <div className="empty">
            <p className="empty-title">
              {page > 0 && members.totalElements > 0 ? "이 페이지에는 회원이 없어요" : "조건에 맞는 회원이 없어요"}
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
