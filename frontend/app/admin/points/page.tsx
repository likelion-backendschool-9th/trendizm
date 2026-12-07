import Link from "next/link";
import { Suspense } from "react";
import { adminLoadError } from "@/app/admin/components/AdminLoadError";
import AdminPage from "@/app/admin/components/AdminPage";
import {
  AdminFilters,
  AdminHeading,
  AdminSearch,
  AdminStack,
  AdminStats,
  AdminToolbar,
} from "@/app/admin/components/AdminParts";
import { formatCount } from "@/app/admin/_lib/format";
import { firstParam } from "@/app/admin/_lib/params";
import ChargeTable from "@/app/admin/points/_components/ChargeTable";
import type { AdminPointCharge, AdminPointStats } from "@/app/admin/points/_lib/types";
import { serverFetch } from "@/lib/api/server";
import { toApiPage, type PageResponse } from "@/lib/api/types";

const PATH = "/admin/points";
const PAGE_SIZE = 20;
const MAX_KEYWORD_LENGTH = 100;

/** 충전 목록 필터. 첫 번째가 기본값이다. 결제 대기(READY)는 전체에도 넣지 않는다 */
const FILTERS = [
  { slug: "all", label: "전체" },
  { slug: "granted", label: "지급됨" },
  { slug: "refunding", label: "환불 중" },
  { slug: "refunded", label: "환불됨" },
  { slug: "not_granted", label: "지급 안 됨" },
];

type Props = PageProps<"/admin/points">;

export default function AdminPointsPage({ searchParams }: Props) {
  return (
    <AdminPage
      title="포인트 관리"
      current="포인트 관리"
      description="포인트 충전 내역을 확인하고 환불과 결제 취소를 처리합니다."
    >
      <AdminHeading>충전 현황</AdminHeading>
      <Suspense fallback={<p className="empty">불러오는 중...</p>}>
        <PointSection searchParams={searchParams} />
      </Suspense>
    </AdminPage>
  );
}

// 현황 숫자, 필터·검색, 목록. 조건은 주소(?filter=&q=&page=)에 둬서 새로고침·뒤로 가기에도 유지된다.
async function PointSection({ searchParams }: Pick<Props, "searchParams">) {
  const params = await searchParams;
  const filter = FILTERS.find((option) => option.slug === firstParam(params.filter)) ?? FILTERS[0];
  const keyword = firstParam(params.q)?.trim() ?? "";
  const page = toApiPage(firstParam(params.page));
  const query = new URLSearchParams({
    filter: filter.slug,
    q: keyword,
    page: String(page),
    size: String(PAGE_SIZE),
  });

  let stats: AdminPointStats;
  let found: { charges: PageResponse<AdminPointCharge>; memberSearchTruncated: boolean };
  try {
    [stats, found] = await Promise.all([
      serverFetch<AdminPointStats>("/api/admin/points/stats", { withAuth: true }),
      serverFetch<{ charges: PageResponse<AdminPointCharge>; memberSearchTruncated: boolean }>(
        `/api/admin/points/charges?${query}`,
        { withAuth: true },
      ),
    ]);
  } catch (error) {
    return adminLoadError(error, PATH);
  }

  const { charges } = found;
  const filterHref = (slug: string) =>
    `${PATH}?${new URLSearchParams({ filter: slug, ...(keyword && { q: keyword }) })}`;

  return (
    <AdminStack>
      <AdminStats
        stats={[
          { label: "이번 달 충전 금액", value: `${formatCount(stats.monthlyChargeAmount)}원` },
          { label: "이번 달 환불 금액", value: `${formatCount(stats.monthlyRefundAmount)}원` },
          { label: "환불 중", value: formatCount(stats.refundingCount) },
          { label: "지급 안 됨(취소 필요)", value: formatCount(stats.cancelRequiredCount) },
        ]}
      />
      <AdminToolbar>
        <AdminFilters
          label="충전 상태"
          filters={FILTERS.map(({ slug, label }) => ({
            label,
            href: filterHref(slug),
            current: slug === filter.slug,
          }))}
        />
        <AdminSearch
          placeholder="주문번호, 닉네임 또는 이메일"
          name="q"
          action={PATH}
          defaultValue={keyword}
          hidden={{ filter: filter.slug }}
          maxLength={MAX_KEYWORD_LENGTH}
        />
      </AdminToolbar>
      {/* 회원 검색은 최근 가입한 100명까지만 찾는다. 넘치면 목록 건수만으로는 잘린 줄 몰라서 알린다 */}
      {found.memberSearchTruncated && (
        <p role="status" className="field-hint">
          닉네임·이메일에 걸린 회원이 100명 이상이라 최근 가입한 100명의 충전만 보여요. 검색어를 더 구체적으로 적어 주세요.
        </p>
      )}
      <ChargeTable
        key={query.toString()}
        charges={charges}
        empty={
          <div className="empty">
            <p className="empty-title">
              {page > 0 && charges.totalElements > 0 ? "이 페이지에는 충전이 없어요" : "조건에 맞는 충전이 없어요"}
            </p>
            {(page > 0 || keyword) && (
              <Link href={page > 0 ? filterHref(filter.slug) : PATH} className="btn btn-secondary btn-sm">
                {page > 0 ? "첫 페이지로" : "조건 지우기"}
              </Link>
            )}
          </div>
        }
      />
    </AdminStack>
  );
}
