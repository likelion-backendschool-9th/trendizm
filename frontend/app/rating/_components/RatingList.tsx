import Link from "next/link";
import RatingCategoryNav from "@/app/rating/_components/RatingCategoryNav";
import RatingImage from "@/app/rating/_components/RatingImage";
import styles from "@/app/rating/_components/RatingList.module.css";
import SortSelect from "@/app/rating/_components/SortSelect";
import Stars from "@/app/rating/_components/Stars";
import {
  DEFAULT_STATUS_LABELS,
  RATING_STATUSES,
  findCategory,
  type RatingStatusSlug,
} from "@/app/rating/_lib/categories";
import { formatDate, formatScore } from "@/app/rating/_lib/format";
import type {
  ContentSort,
  RatingContentSummary,
  RatingReviewItem,
  SentimentStats,
} from "@/app/rating/_lib/types";
import Icon from "@/components/Icon";
import Pagination from "@/components/Pagination";
import { toUiPage, type PageResponse } from "@/lib/api/types";

type RatingListProps = {
  cate?: string;
  subcate?: string;
  status?: RatingStatusSlug;
  sort: ContentSort;
  contents: PageResponse<RatingContentSummary>;
};

// 관람 등급 배지 색 (styles/components-b.css의 .b-age-*). 여기 없는 등급은 회색으로 보인다
const AGE_CLASSES: Record<number, string> = {
  19: "b-age-19",
  15: "b-age-15",
  12: "b-age-12",
  0: "b-age-all",
};

// 와이어프레임: 컨텐츠 별 호/불호 평점 (rating) - 수정본
// /rating, /rating/cate/[cate], /rating/cate/[cate]/[subcate]가 함께 쓴다.
// 카드에는 집계(비율·평균 별점)와 좋아요·싫어요 후기 미리보기(공감 많은 순 2개씩)를 보여 준다.
// 콘텐츠마다 테두리 상자로 나눈다. 상자 안: 포스터 + 정보 머리, 그 아래 좋아한 사람들·싫어한 사람들 두 칸.
// TODO(rating): 사용자군 태그(TOP5)는 회원 프로필 조회(findProfiles)가 생기면 붙인다.
export default function RatingList({ cate, subcate, status, sort, contents }: RatingListProps) {
  const category = cate ? findCategory(cate) : undefined;
  const statusLabels = category?.statusLabels ?? DEFAULT_STATUS_LABELS;
  const basePath = ["/rating", cate && `cate/${cate}`, subcate].filter(Boolean).join("/");
  const currentSub = category?.subcategories.find((sub) => sub.slug === subcate)?.name;

  return (
    <main className="b-page b-page-wide">
      <div className={`b-wrap b-wrap-list ${styles.wrap}`}>
        <h1 className="b-h-page b-h-page-lg">호·불호 평점</h1>

        <RatingCategoryNav cate={cate} subcate={subcate} />

        <div className="b-toolbar">
          <p>
            {category ? `${category.name} › ${currentSub ?? "전체"}` : "전체"}{" "}
            <b className="num">{contents.totalElements}</b>개
          </p>
          <div className={styles.filters}>
            <nav aria-label="진행 상태" className="b-seg">
              {[undefined, ...RATING_STATUSES].map((option) => (
                <Link
                  key={option ?? "all"}
                  href={listHref(basePath, option, sort)}
                  aria-current={option === status ? "page" : undefined}
                >
                  {option ? statusLabels[option] : "전체"}
                </Link>
              ))}
            </nav>
            <SortSelect basePath={basePath} status={status} sort={sort} />
          </div>
        </div>

        {contents.content.length === 0 ? (
          <div className="b-empty">
            <span className="b-empty-em" aria-hidden>
              <Icon name="rating" />
            </span>
            <p>아직 등록된 콘텐츠가 없어요.</p>
          </div>
        ) : (
          <section aria-label="콘텐츠 목록" className={styles.list}>
            {contents.content.map((content) => (
              <article key={content.id} className={styles.card}>
                <Link href={`/rating/${content.id}/like`} className={styles.head}>
                  <RatingImage src={content.imageUrl} alt={content.title} />
                  <div className={styles.info}>
                    <p className="b-mut b-fs-meta">
                      {content.category.label} › {content.subcategory.label}
                    </p>
                    <div className={styles.titleRow}>
                      <h2 className={styles.title}>{content.title}</h2>
                      {content.ageRating !== null && <AgeBadge age={content.ageRating} />}
                    </div>
                    <p className={styles.meta}>
                      <span className="b-tag">{content.status.label}</span>
                      {content.releasedAt && (
                        <span className="b-mut num">{formatDate(content.releasedAt)} 공개</span>
                      )}
                    </p>
                    <RatioBar stats={content.stats} />
                  </div>
                </Link>

                <div className={styles.people}>
                  <ReactionPanel
                    href={`/rating/${content.id}/like`}
                    title="좋아한 사람들"
                    count={content.stats.likeCount}
                    average={content.stats.likeAverageScore}
                    previews={content.likePreviews ?? []}
                  />
                  <ReactionPanel
                    href={`/rating/${content.id}/dislike`}
                    title="싫어한 사람들"
                    count={content.stats.dislikeCount}
                    average={content.stats.dislikeAverageScore}
                    previews={content.dislikePreviews ?? []}
                  />
                </div>

                {/* 버튼 안의 글자 조각 사이에 간격(gap)이 끼지 않게 한 문자열로 둔다 */}
                <Link href={`/rating/${content.id}/like`} className={`b-btn b-btn-sec b-btn-sm ${styles.all}`}>
                  {`리뷰 전체 보기 (${content.stats.likeCount + content.stats.dislikeCount})`}
                </Link>
              </article>
            ))}
          </section>
        )}

        <Pagination variant="b" currentPage={toUiPage(contents.page)} totalPages={contents.totalPages} />
      </div>
    </main>
  );
}

/** 관람 등급 배지. 0이면 전체 이용가 */
export function AgeBadge({ age }: { age: number }) {
  return (
    <span
      aria-label={age === 0 ? "전체 이용가" : `${age}세 이상`}
      className={`b-age ${AGE_CLASSES[age] ?? styles.ageOther}`}
    >
      {age === 0 ? "ALL" : age}
    </span>
  );
}

/** 좋아요·싫어요 비율 막대. 후기가 없으면 "-"와 빈 막대 */
export function RatioBar({ stats }: { stats: SentimentStats }) {
  const likeRatio = stats.likeRatio;
  const dislikeRatio = likeRatio === null ? null : 100 - likeRatio;

  return (
    <div className={styles.ratio}>
      <p className={styles.ratioLine}>
        <span>
          <b className={styles.like}>좋아요 {likeRatio === null ? "-" : `${likeRatio}%`}</b>{" "}
          <span className="b-mut num">{stats.likeCount}명</span>
        </span>
        <span>
          <b>싫어요 {dislikeRatio === null ? "-" : `${dislikeRatio}%`}</b>{" "}
          <span className="b-mut num">{stats.dislikeCount}명</span>
        </span>
      </p>
      {/* 비율은 위 글자로 읽히므로 막대는 스크린 리더에서 뺀다. 후기가 없으면 빈 막대다 */}
      <div aria-hidden className="b-ratio">
        {likeRatio !== null && (
          <>
            <span className="b-ratio-l" style={{ width: `${likeRatio}%` }} />
            <span className="b-ratio-d" style={{ width: `${100 - likeRatio}%` }} />
          </>
        )}
      </div>
    </div>
  );
}

/** 목록 주소. 진행 상태와 정렬을 쿼리로 붙이고, 기본값(전체·최신순)은 뺀다 */
function listHref(basePath: string, status: RatingStatusSlug | undefined, sort: ContentSort): string {
  const query = new URLSearchParams();
  if (status) {
    query.set("status", status);
  }
  if (sort !== "latest") {
    query.set("sort", sort);
  }
  const search = query.toString();
  return search ? `${basePath}?${search}` : basePath;
}

/** 좋아요·싫어요 칸. 평균 별점, 후기 수, 공감 많은 후기 미리보기 */
function ReactionPanel({
  href,
  title,
  count,
  average,
  previews,
}: {
  href: string;
  title: string;
  count: number;
  average: number | null;
  previews: RatingReviewItem[];
}) {
  return (
    <section>
      <header className={styles.panelHead}>
        <h3>
          <Link href={href} className={styles.panelLink}>
            {title} <span className="b-mut b-fs-meta b-fw-normal">후기 {count}개 ›</span>
          </Link>
        </h3>
        <p className={styles.panelScore}>
          <Stars score={average ?? 0} />
          <span className="num">{formatScore(average)}</span>
        </p>
      </header>

      {previews.length === 0 ? (
        <p className={styles.panelEmpty}>아직 후기가 없어요.</p>
      ) : (
        <ul aria-label="후기 미리보기">
          {previews.map((review) => (
            <li key={review.id} className={styles.rv}>
              <p className={styles.rvTop}>
                <b>{review.authorNickname}</b>
                {review.progress !== null && <span className="b-tag">{review.progress}화까지 시청</span>}
              </p>
              <p className={styles.rvTitleRow}>
                <Stars score={review.score} />
                {/* 작성자가 가린 후기는 목록 미리보기에서 제목·본문 대신 경고문만 보여 준다 */}
                {!review.warning && <strong className={styles.rvTitle}>{review.title}</strong>}
              </p>
              {review.warning ? (
                <p className={styles.rvHidden}>
                  <Icon name="alert" size={14} strokeWidth={2} />
                  가린 후기예요 · {review.warning}
                </p>
              ) : (
                // 두 줄이 넘으면 말줄임표로 자른다
                <p className={styles.rvBody}>{review.body}</p>
              )}
              <p className={styles.rvFoot}>
                <time className="num">{formatDate(review.createdAt)}</time>
                <span className="b-dot" aria-hidden />
                <span>
                  공감 <span className="num">{review.likeCount}</span>
                </span>
              </p>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
