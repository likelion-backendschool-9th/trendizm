import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { firstParam } from "@/app/admin/_lib/params";
import { adminLoadError } from "@/app/admin/components/AdminLoadError";
import AdminPage from "@/app/admin/components/AdminPage";
import {
  AdminFilters,
  AdminHeading,
  AdminNote,
  AdminSearch,
  AdminStack,
  AdminToolbar,
} from "@/app/admin/components/AdminParts";
import ContentTable from "@/app/admin/ratings/_components/ContentTable";
import RankingCard from "@/app/admin/ratings/_components/RankingCard";
import type { AdminRatingContent } from "@/app/admin/ratings/_lib/types";
import { RATING_CATEGORIES } from "@/app/rating/_lib/categories";
import Icon from "@/components/Icon";
import { serverFetch } from "@/lib/api/server";
import { toApiPage, type PageResponse } from "@/lib/api/types";

// 와이어프레임: 관리자 · 호불호 평점 콘텐츠 관리 (admin/ratings)

const PATH = "/admin/ratings";
const PAGE_SIZE = 10;
/** API가 받는 검색어 길이 */
const MAX_KEYWORD_LENGTH = 100;

/** 공개 상태 필터. 첫 번째가 기본값이다 */
const VISIBILITIES = [
  { slug: "all", label: "전체" },
  { slug: "public", label: "공개" },
  { slug: "hidden", label: "숨김" },
];

/** 분류 필터. 첫 번째(빈 slug)가 전체다. 대분류는 사용자 화면과 같은 목록(rating/_lib/categories)을 쓴다 */
const CATEGORY_FILTERS = [
  { slug: "", label: "전체" },
  ...RATING_CATEGORIES.map(({ slug, name }) => ({ slug, label: name })),
];

type Props = PageProps<"/admin/ratings">;

export const metadata: Metadata = {
  title: "호불호 평점 콘텐츠 · 관리자",
};

export default function AdminRatingsPage({ searchParams }: Props) {
  return (
    <AdminPage
      title="호불호 평점 콘텐츠 관리"
      current="호불호 평점 콘텐츠 관리"
      description="평점 대상 콘텐츠와 호불호·리뷰 현황을 관리합니다."
    >
      <AdminHeading
        action={
          // 콘텐츠 등록은 #168 범위가 아니라 다음 이슈에서 만든다
          <button type="button" className="btn btn-primary" disabled>
            <Icon name="plus" size={16} />
            콘텐츠 등록
          </button>
        }
      >
        호불호 평점 콘텐츠 현황
      </AdminHeading>
      {/* searchParams는 요청이 와야 알 수 있어서 읽는 부분을 Suspense로 감싼다 */}
      <Suspense fallback={<p className="empty">불러오는 중...</p>}>
        <ContentSection searchParams={searchParams} />
      </Suspense>
      <AdminNote>
        참여자는 공개 후기를 남긴 회원(좋아요+싫어요) · 특성은 회원이 고른 사용자화 정보 기준 · 신고는 그 콘텐츠 후기에
        걸린 처리 대기 건수로, 신고 내역에서 처리
      </AdminNote>
    </AdminPage>
  );
}

// 참여도 순위, 필터·검색, 목록. 조건은 주소(?visibility=&category=&q=&page=)에 둬서 새로고침·뒤로 가기에도 유지된다.
async function ContentSection({ searchParams }: Pick<Props, "searchParams">) {
  const params = await searchParams;
  const visibility =
    VISIBILITIES.find((option) => option.slug === firstParam(params.visibility)) ?? VISIBILITIES[0];
  const category = CATEGORY_FILTERS.find((option) => option.slug === firstParam(params.category)) ?? CATEGORY_FILTERS[0];
  const keyword = firstParam(params.q)?.trim() ?? "";
  const page = toApiPage(firstParam(params.page));
  const query = new URLSearchParams({
    visibility: visibility.slug,
    category: category.slug,
    q: keyword,
    page: String(page),
    size: String(PAGE_SIZE),
  });

  let ranking: AdminRatingContent[];
  let contents: PageResponse<AdminRatingContent>;
  try {
    [ranking, contents] = await Promise.all([
      serverFetch<AdminRatingContent[]>("/api/admin/ratings/ranking", { withAuth: true }),
      serverFetch<PageResponse<AdminRatingContent>>(`/api/admin/ratings/contents?${query}`, { withAuth: true }),
    ]);
  } catch (error) {
    return adminLoadError(error, PATH);
  }

  // 조건을 바꾸면 나머지 조건과 검색어는 두고 첫 페이지부터 본다
  const href = (next: { visibility?: string; category?: string }) => {
    const nextVisibility = next.visibility ?? visibility.slug;
    const nextCategory = next.category ?? category.slug;
    return `${PATH}?${new URLSearchParams({
      visibility: nextVisibility,
      ...(nextCategory && { category: nextCategory }),
      ...(keyword && { q: keyword }),
    })}`;
  };

  return (
    <AdminStack>
      <RankingCard ranking={ranking} />
      <AdminToolbar>
        <AdminFilters
          label="상태"
          filters={VISIBILITIES.map(({ slug, label }) => ({
            label,
            href: href({ visibility: slug }),
            current: slug === visibility.slug,
          }))}
        />
        <AdminFilters
          label="분류"
          filters={CATEGORY_FILTERS.map(({ slug, label }) => ({
            label,
            href: href({ category: slug }),
            current: slug === category.slug,
          }))}
        />
        <AdminSearch
          placeholder="콘텐츠 제목 검색"
          name="q"
          action={PATH}
          defaultValue={keyword}
          hidden={{ visibility: visibility.slug, ...(category.slug && { category: category.slug }) }}
          maxLength={MAX_KEYWORD_LENGTH}
        />
      </AdminToolbar>
      <ContentTable
        // 조건이 바뀌면 고른 콘텐츠와 안내를 처음 상태로 되돌린다
        key={query.toString()}
        contents={contents}
        empty={
          <div className="empty">
            <p className="empty-title">
              {page > 0 && contents.totalElements > 0 ? "이 페이지에는 콘텐츠가 없어요" : "조건에 맞는 콘텐츠가 없어요"}
            </p>
            {(page > 0 || keyword || category.slug || visibility.slug !== VISIBILITIES[0].slug) && (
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
