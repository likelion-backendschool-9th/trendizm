import Link from "next/link";
import { unstable_rethrow } from "next/navigation";
import { Suspense } from "react";
import styles from "@/app/rating/_components/RatingDetail.module.css";
import RatingImage from "@/app/rating/_components/RatingImage";
import { AgeBadge, RatioBar } from "@/app/rating/_components/RatingList";
import ReviewArea from "@/app/rating/_components/ReviewArea";
import Stars from "@/app/rating/_components/Stars";
import { PROGRESS_SUBCATEGORIES } from "@/app/rating/_lib/categories";
import { extraLabels, formatDate, formatScore } from "@/app/rating/_lib/format";
import type { RatingAudience, RatingContentDetail, RatingReviewItem, Sentiment } from "@/app/rating/_lib/types";
import Icon from "@/components/Icon";
import SaveButton from "@/components/SaveButton";
import { serverFetch } from "@/lib/api/server";
import type { PageResponse } from "@/lib/api/types";

type RatingDetailProps = {
  content: RatingContentDetail;
  sentiment: Sentiment;
  reviews: PageResponse<RatingReviewItem>;
  /** 로그인한 사람이 이 콘텐츠에 쓴 후기 (없거나 로그인하지 않았으면 null) */
  myReview: RatingReviewItem | null;
  /** 액세스 토큰 없이(로그인하지 않은 사람 기준으로) 그렸는지. 재발급 뒤 값이 바뀌면 후기 영역을 새로 그린다 */
  asGuest: boolean;
  /** 보는 사람이 이 콘텐츠를 저장했는지(로그인하지 않았으면 false) */
  saved: boolean;
};

const SENTIMENT_NAME: Record<Sentiment, string> = { like: "좋아요", dislike: "싫어요" };
/** 탭 이름과 사용자군 문구에 쓰는 말 */
const SENTIMENT_PEOPLE: Record<Sentiment, string> = { like: "좋아한 사람들", dislike: "싫어한 사람들" };
const SENTIMENT_DID: Record<Sentiment, string> = { like: "좋아했어요", dislike: "싫어했어요" };

// 와이어프레임: 컨텐츠 별 호/불호 평점 - 상세 (rating/[id]/like, rating/[id]/dislike)
// 콘텐츠 정보, 좋아요·싫어요 탭, 고른 쪽의 집계와 후기 목록·작성 폼을 보여 준다.
// 배치: 포스터 + 정보 머리(숫자 3칸, 비율 막대) → 좋아한/싫어한 사람들 두 칸 탭 → 사용자군·평균 별점 줄 → 후기.
// 사용자군 줄에는 고른 쪽에 후기를 남긴 회원들의 공통 특성(연령대·성별·MBTI·직업·취미 중 가장 많이 고른 값)을 보인다.
// 와이어프레임의 상세 댓글 작성은 ERD에서 빠져서 넣지 않는다.
export default function RatingDetail({
  content,
  sentiment,
  reviews,
  myReview,
  asGuest,
  saved,
}: RatingDetailProps) {
  const extras = extraLabels(content.extra);
  const count = sentiment === "like" ? content.stats.likeCount : content.stats.dislikeCount;
  const average =
    sentiment === "like" ? content.stats.likeAverageScore : content.stats.dislikeAverageScore;
  const likeRatio = content.stats.likeRatio;
  const ratios: Record<Sentiment, number | null> = {
    like: likeRatio,
    dislike: likeRatio === null ? null : 100 - likeRatio,
  };
  // 공개일과 추가 정보를 가운뎃점으로 이어 한 줄로 보인다. 예: 2026.10.28 공개 · 시즌 2 · 에피소드당 60분
  const facts = [content.releasedAt && `${formatDate(content.releasedAt)} 공개`, ...extras].filter(Boolean);

  return (
    <main className="b-page b-page-wide">
      <div className={`b-wrap b-wrap-read ${styles.wrap}`}>
        <nav aria-label="경로" className="b-crumb">
          <Link href="/rating">호·불호 평점</Link>
          <span aria-hidden>›</span>
          <Link href={`/rating/cate/${content.category.slug}`}>{content.category.label}</Link>
          <span aria-hidden>›</span>
          <Link href={`/rating/cate/${content.category.slug}/${content.subcategory.slug}`}>
            {content.subcategory.label}
          </Link>
          <span aria-hidden>›</span>
          <span aria-current="page">{content.title}</span>
        </nav>

        <section aria-label="콘텐츠 기본 정보" className={styles.head}>
          <RatingImage src={content.imageUrl} alt={content.title} />
          <div className={styles.info}>
            <div className={styles.titleRow}>
              <h1 className="b-h-page">{content.title}</h1>
              {content.ageRating !== null && <AgeBadge age={content.ageRating} />}
              <span className={styles.save}>
                <SaveButton path={`/api/ratings/${content.id}/saved`} saved={saved} />
              </span>
            </div>
            <p className={styles.meta}>
              <span className="b-tag">{content.status.label}</span>
              {facts.length > 0 && <span className="b-mut num">{facts.join(" · ")}</span>}
            </p>
            {content.description && <p className={styles.description}>{content.description}</p>}

            <dl className={styles.statline}>
              <div>
                <dt>전체 평가</dt>
                <dd className="num">{content.stats.likeCount + content.stats.dislikeCount}명</dd>
              </div>
              <div>
                <dt>좋아요 평균 별점</dt>
                <dd className="num">
                  <span aria-hidden className={styles.statStar}>
                    ★
                  </span>{" "}
                  {formatScore(content.stats.likeAverageScore)}
                </dd>
              </div>
              <div>
                <dt>싫어요 평균 별점</dt>
                <dd className="num">
                  <span aria-hidden className={styles.statStar}>
                    ★
                  </span>{" "}
                  {formatScore(content.stats.dislikeAverageScore)}
                </dd>
              </div>
            </dl>
            <RatioBar stats={content.stats} />
          </div>
        </section>

        <nav aria-label="반응 선택" className={styles.sent}>
          {(["like", "dislike"] as const).map((option) => (
            <Link
              key={option}
              href={`/rating/${content.id}/${option}`}
              aria-current={option === sentiment ? "page" : undefined}
              // 탭의 폭을 실제 비율만큼 나눈다(75% : 25%). 평가가 없으면 반반이다. 글자가 잘리지 않는 최소 폭은 CSS가 지킨다
              style={{ flexBasis: `${ratios[option] ?? 50}%` }}
            >
              <span className={styles.sentName}>{SENTIMENT_PEOPLE[option]}</span>
              <span className={`num ${styles.sentNum}`}>
                {ratios[option] === null ? "-" : `${ratios[option]}%`}
              </span>
            </Link>
          ))}
        </nav>

        <section aria-label={`${SENTIMENT_NAME[sentiment]}한 사람들`} className={`b-toolbar ${styles.audience}`}>
          <div className={styles.audienceText}>
            <h2 className={styles.audienceTitle}>주로 이런 사람들이 {SENTIMENT_DID[sentiment]}</h2>
            {/* 공통 특성은 가장 무거운 조회라, 기다리는 동안 나머지 화면을 먼저 보여 준다 */}
            <Suspense fallback={<p className="b-mut b-fs-meta">공통 특성을 불러오는 중이에요</p>}>
              <AudienceTraits contentId={content.id} sentiment={sentiment} />
            </Suspense>
          </div>
          <div className={styles.average}>
            <p className="b-mut b-fs-meta">
              <span className="num">{count}</span>명의 평균 별점
            </p>
            <p className={styles.averageScore}>
              <Stars score={average ?? 0} />
              <b className="num">{formatScore(average)}</b>
            </p>
          </div>
        </section>

        <ReviewArea
          // 탭을 바꾸면 목록·폼 상태를 새로 시작한다.
          // 토큰 재발급 뒤에도 새로 시작해야 내 후기·공감 여부가 반영된다(목록을 처음 받은 값으로 상태에 담아 두므로).
          key={`${content.id}-${sentiment}-${asGuest ? "guest" : "viewer"}`}
          contentId={content.id}
          sentiment={sentiment}
          initialPage={reviews}
          initialMyReview={myReview}
          askProgress={PROGRESS_SUBCATEGORIES.has(content.subcategory.slug)}
          asGuest={asGuest}
          // 출시 예정 콘텐츠는 후기를 받지 않는다(#272, 백엔드 RatingServiceImpl.saveReview)
          released={content.status.slug !== "upcoming"}
        />

        <Link href="/rating" className={`b-btn b-btn-sec ${styles.back}`}>
          <Icon name="list" size={16} />
          목록으로
        </Link>
      </div>
    </main>
  );
}

/**
 * 공통 특성 알약(테두리만 있는 칩). 값이 있는 항목만 보이고, 항목 이름은 화면 읽기 프로그램에만 읽힌다. 회원이 적으면(백엔드가 값을 숨김) 몇 명이 더 필요한지 안내한다.
 * 회원 수는 보여 주지 않는다(참여자가 적을 때 누가 남겼는지 짐작되지 않도록 백엔드가 기준을 정한다)
 */
async function AudienceTraits({ contentId, sentiment }: { contentId: number; sentiment: Sentiment }) {
  let audience: RatingAudience;
  try {
    audience = await serverFetch<RatingAudience>(`/api/ratings/${contentId}/audience?sentiment=${sentiment}`);
  } catch (error) {
    // 부가 정보라 받지 못해도 안내만 한다. 미리 그리기 중단 같은 Next 내부 신호는 다시 던진다(HomeRatings와 같다)
    unstable_rethrow(error);
    return <p className="b-mut b-fs-meta">공통 특성을 불러오지 못했어요</p>;
  }
  if (!audience.enough) {
    return (
      <p className="b-mut b-fs-meta">
        {SENTIMENT_NAME[sentiment]} 후기를 남긴 사람이 {audience.minParticipants}명 이상 모이면 공통 특성을 보여 드려요
      </p>
    );
  }
  const shown = audience.traits.filter((trait) => trait.value !== null);
  if (shown.length === 0) {
    return <p className="b-mut b-fs-meta">아직 뚜렷한 공통 특성이 없어요</p>;
  }
  return (
    <ul className={`b-chips ${styles.traits}`} aria-label="공통 특성">
      {shown.map((trait) => (
        <li key={trait.code} className="b-chip">
          <span className="sr-only">{trait.label} </span>
          {trait.value}
        </li>
      ))}
    </ul>
  );
}
