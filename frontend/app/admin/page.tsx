import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { formatCount, formatDate } from "@/app/admin/_lib/format";
import AdminPage from "@/app/admin/components/AdminPage";
import { AdminHeading, AdminStats } from "@/app/admin/components/AdminParts";
import { adminLoadError } from "@/app/admin/components/AdminLoadError";
import AdminReissue from "@/app/admin/components/AdminReissue";
import { platformLabel } from "@/app/admin/feeds/_lib/display";
import type { AdminFeed } from "@/app/admin/feeds/_lib/types";
import type { AdminItemQuestion, AdminItemStats } from "@/app/admin/items/_lib/types";
import type { AdminMemberStats } from "@/app/admin/members/_lib/types";
import type { AdminMeme, AdminMemeStats } from "@/app/admin/memes/_lib/types";
import type { AdminRatingContent } from "@/app/admin/ratings/_lib/types";
import styles from "@/app/admin/page.module.css";
import Icon from "@/components/Icon";
import { serverFetch } from "@/lib/api/server";
import { ApiError, type PageResponse } from "@/lib/api/types";

// 와이어프레임: 관리자 · 대시보드 (admin)

/** 관리 항목별 최근 목록에 보일 개수 */
const RECENT_SIZE = 5;

type Row = { id: number; name: string; meta: string; date: string };

/** 밈 보조 정보 뒤에 붙이는 상태. 경고 밈도 사용자에게 보이지만 공개 밈과 구별되게 적는다 */
const MEME_STATUS_SUFFIX: Record<AdminMeme["status"], string> = {
  public: "",
  warned: " · 경고",
  hidden: " · 숨김",
};

/** 한 칸의 결과. 불러오지 못했으면 rows·value 대신 failed */
type Loaded<T> = { ok: true; value: T } | { ok: false };

export const metadata: Metadata = {
  title: "대시보드 · 관리자",
};

export default function AdminDashboardPage() {
  return (
    <AdminPage
      title="관리자 대시보드"
      description="서비스 현황을 확인하고 각 관리 메뉴로 이동합니다."
    >
      <AdminHeading description="주요 서비스 지표와 관리 영역을 한곳에서 확인합니다.">
        운영 요약
      </AdminHeading>
      {/* 쿠키로 관리자를 확인하며 불러와서 요청이 와야 알 수 있다. 읽는 부분을 Suspense로 감싼다 */}
      <Suspense fallback={<p className="empty">불러오는 중...</p>}>
        <Dashboard />
      </Suspense>
    </AdminPage>
  );
}

// 지표와 최근 목록을 한 번에 부르되 칸마다 따로 결과를 본다. 한 API가 서버 오류(4xx·5xx)로 실패해도 그 칸에만 안내를 보인다.
// 401(토큰 무효)이면 칸마다 재발급하지 않고 화면 전체에 재발급을 한 번만 그린다(AdminReissue).
async function Dashboard() {
  const results = await Promise.allSettled([
    serverFetch<AdminMemberStats>("/api/admin/members/stats", { withAuth: true }),
    serverFetch<AdminMemeStats>("/api/admin/memes/stats", { withAuth: true }),
    serverFetch<AdminItemStats>("/api/admin/items/stats", { withAuth: true }),
    serverFetch<PageResponse<AdminMeme>>(`/api/admin/memes?size=${RECENT_SIZE}`, { withAuth: true }),
    serverFetch<PageResponse<AdminItemQuestion>>(`/api/admin/items/questions?size=${RECENT_SIZE}`, {
      withAuth: true,
    }),
    // 평점은 현황 API가 없어 목록 한 번으로 전체 개수(지표)와 최근 목록을 함께 받는다(숨긴 콘텐츠 포함)
    serverFetch<PageResponse<AdminRatingContent>>(`/api/admin/ratings/contents?size=${RECENT_SIZE}`, {
      withAuth: true,
    }),
    // 피드는 현황 API(/api/admin/feeds/stats)도 있지만, 목록의 totalElements가 같은 수(숨긴 피드 포함 전체)라
    // 요청을 하나 줄이려고 목록 한 번으로 전체 개수와 최근 저장한 목록을 함께 받는다
    serverFetch<PageResponse<AdminFeed>>(`/api/admin/feeds?size=${RECENT_SIZE}`, { withAuth: true }),
  ]);
  // 서버에 닿지 못한 오류(status 0)와 예상하지 못한 오류는 다른 관리자 화면처럼 그대로 던진다(app/error.tsx).
  // 요청 때 Next가 먼저 미리 그려 보는 단계에서는 cookies()는 풀리지만 fetch()는 멈춰 있다가 Next 내부 오류로 거절된다.
  // fetchOrNetworkError는 이것을 바꾸지 않고 그대로 던지므로(ApiError가 아님) 여기서도 그대로 던진다.
  // 칸 하나의 실패로 삼키면 그때마다 실패 로그가 남는다
  for (const result of results) {
    if (result.status === "rejected" && !(result.reason instanceof ApiError && result.reason.status !== 0)) {
      throw result.reason;
    }
  }
  // 401(토큰 무효)·403(관리자가 아님)은 칸마다 안내하지 않고 화면 전체에 한 번만 보인다.
  // 401은 재발급을 한 번만 하려는 것이고(리프레시 토큰은 한 번만 쓸 수 있다), 403은 새로고침해도 풀리지 않는다
  const authError = results
    .map((result) => (result.status === "rejected" ? result.reason : null))
    .find((reason) => reason instanceof ApiError && (reason.status === 401 || reason.status === 403));
  if (authError) {
    return authError.status === 401 ? <AdminReissue /> : adminLoadError(authError, "/admin");
  }
  const [members, memes, items, recentMemes, recentQuestions, recentRatings, recentFeeds] = [
    toLoaded(results[0]),
    toLoaded(results[1]),
    toLoaded(results[2]),
    toLoaded(results[3]),
    toLoaded(results[4]),
    toLoaded(results[5]),
    toLoaded(results[6]),
  ];
  const statFailed = !members.ok || !memes.ok || !items.ok || !recentRatings.ok || !recentFeeds.ok;

  return (
    <>
      <section className={styles.section}>
        <div className={styles.subhead}>
          <h3 className={styles.subtitle}>주요 지표</h3>
          {statFailed && <p className={styles.hint}>일부 지표를 불러오지 못했어요 · 새로고침해 주세요</p>}
        </div>
        <AdminStats
          stats={[
            { label: "전체 회원", value: count(members, (stats) => stats.total) },
            { label: "등록된 밈", value: count(memes, (stats) => stats.total) },
            // 추천 아이템 수로 읽히지 않게 질문 글이라고 적는다
            { label: "아이템 질문 글", value: count(items, (stats) => stats.total) },
            { label: "평점 콘텐츠", value: count(recentRatings, (page) => page.totalElements) },
            { label: "피드 영상", value: count(recentFeeds, (page) => page.totalElements) },
          ]}
        />
      </section>

      <section className={styles.section}>
        <div className={styles.subhead}>
          <h3 className={styles.subtitle}>관리 항목별 목록</h3>
          <p className={styles.hint}>최신순 · 최대 {RECENT_SIZE}개 · 숨긴 글 포함</p>
        </div>
        <div className={styles.grid}>
          <RecentCard
            title="밈 등록 관리"
            href="/admin/memes"
            rows={rows(recentMemes, (meme) => ({
              id: meme.id,
              name: meme.word,
              meta: `의견 ${formatCount(meme.interpretationCount)}개${MEME_STATUS_SUFFIX[meme.status]}`,
              date: formatDate(meme.createdAt),
            }))}
          />
          <RecentCard
            title="트렌드 아이템"
            href="/admin/items"
            rows={rows(recentQuestions, (question) => ({
              id: question.id,
              name: question.title,
              meta: `${question.categoryLabel}${question.status === "hidden" ? " · 숨김" : ""}`,
              date: formatDate(question.createdAt),
            }))}
          />
          <RecentCard
            title="호불호 평점 콘텐츠"
            href="/admin/ratings"
            rows={rows(recentRatings, (content) => ({
              id: content.id,
              name: content.title,
              meta: `${content.categoryLabel}/${content.subcategoryLabel}${content.visibility === "hidden" ? " · 숨김" : ""}`,
              date: formatDate(content.createdAt),
            }))}
          />
          <RecentCard
            title="피드 리스트"
            href="/admin/feeds"
            rows={rows(recentFeeds, (feed) => ({
              id: feed.id,
              name: feed.title,
              // 다른 카드처럼 숨긴 피드에는 " · 숨김"을 붙인다(목록은 숨긴 피드도 함께 받는다)
              meta: `${platformLabel(feed.platform)}${feed.hidden ? " · 숨김" : ""}`,
              // 피드 관리 화면(FeedTable)과 같이 목록은 최근 저장한 순, 날짜 칸은 게시일이다. 게시일이 없으면 비운다
              date: feed.publishedAt ? formatDate(feed.publishedAt) : "",
            }))}
          />
        </div>
      </section>
    </>
  );
}

function RecentCard({
  title,
  href,
  rows,
}: {
  title: string;
  href: string;
  /** 목록. 불러오지 못했으면 null */
  rows: Row[] | null;
}) {
  return (
    <section className="card">
      <header className={styles.listHead}>
        <h4 className={styles.listTitle}>{title}</h4>
        <Link href={href} className="section-more">
          전체 보기
          <Icon name="arrow-right" size={14} strokeWidth={2} />
        </Link>
      </header>
      {rows === null ? (
        <p role="alert" className={styles.cardMessage}>
          목록을 불러오지 못했어요 · 새로고침해 주세요
        </p>
      ) : rows.length === 0 ? (
        <p className={styles.cardMessage}>아직 등록된 항목이 없어요</p>
      ) : (
        // 이름 · 보조 정보 · 날짜 세 칸. 줄 사이는 가로선으로 구분한다.
        <ul className={styles.rows}>
          {rows.map((row) => (
            <li key={row.id} className={styles.row}>
              <span className="truncate">{row.name}</span>
              <span className={`truncate ${styles.rowMeta}`}>{row.meta}</span>
              <span className={`num ${styles.rowDate}`}>{row.date}</span>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

/** 서버 오류(4xx·5xx)는 칸마다 안내로 보인다. 서버 로그에는 남겨 원인을 찾을 수 있게 한다 */
function toLoaded<T>(result: PromiseSettledResult<T>): Loaded<T> {
  if (result.status === "fulfilled") {
    return { ok: true, value: result.value };
  }
  console.error("관리자 대시보드 일부를 불러오지 못함", result.reason);
  return { ok: false };
}

function count<T>(loaded: Loaded<T>, pick: (value: T) => number) {
  return loaded.ok ? formatCount(pick(loaded.value)) : "—";
}

function rows<T>(loaded: Loaded<PageResponse<T>>, toRow: (item: T) => Row): Row[] | null {
  return loaded.ok ? loaded.value.content.map(toRow) : null;
}
