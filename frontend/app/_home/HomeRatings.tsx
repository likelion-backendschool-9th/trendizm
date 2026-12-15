import Link from "next/link";
import { unstable_rethrow } from "next/navigation";
import styles from "@/app/page.module.css";
import type { RatingContentSummary } from "@/app/rating/_lib/types";
import Icon from "@/components/Icon";
import { serverFetch } from "@/lib/api/server";
import type { PageResponse } from "@/lib/api/types";

// 메인페이지의 호·불호 평점. 후기가 많은 콘텐츠 3개를 포스터와 비율 막대로 보여 준다.
// serverFetch를 부르므로 app/page.tsx에서 <Suspense>로 감싼다.

const SIZE = 3;

export default async function HomeRatings() {
  let contents: RatingContentSummary[];
  try {
    const page = await serverFetch<PageResponse<RatingContentSummary>>(`/api/ratings?page=0&size=${SIZE}&sort=reviews`);
    contents = page.content;
  } catch (error) {
    // Next 내부 오류(미리 그리기 중단, notFound·redirect 등)는 삼키지 않고 다시 던진다(#176)
    unstable_rethrow(error);
    // 메인페이지는 한 구역이 실패해도 나머지를 보여 준다
    return <p className={`b-empty ${styles.blockEmpty}`}>평점을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.</p>;
  }
  if (contents.length === 0) {
    return <p className={`b-empty ${styles.blockEmpty}`}>아직 등록된 콘텐츠가 없어요.</p>;
  }

  return (
    <ul>
      {contents.map((content) => {
        const { likeCount, dislikeCount, likeRatio } = content.stats;
        return (
          <li key={content.id}>
            <Link href={`/rating/${content.id}/like`} className={styles.rt}>
              <span className={`b-thumb b-thumb-poster ${styles.rtThumb}`}>
                {content.imageUrl ? (
                  // 관리자가 등록한 외부 이미지 주소라 next/image의 허용 도메인 설정을 쓸 수 없어서 <img>를 쓴다.
                  // eslint-disable-next-line @next/next/no-img-element
                  <img src={content.imageUrl} alt="" loading="lazy" />
                ) : (
                  <Icon name="image" size={18} />
                )}
              </span>
              <div className={styles.rtBody}>
                <div className={styles.rtTop}>
                  <h3 className={`truncate ${styles.rowTitle}`}>{content.title}</h3>
                  <span className="b-tag">{content.category.label}</span>
                </div>
                {likeRatio === null ? (
                  <p className={styles.pct}>첫 후기를 기다리고 있어요</p>
                ) : (
                  <>
                    <div className={styles.pct}>
                      <span className="num">
                        <b>호 {likeRatio}%</b> · 불호 {100 - likeRatio}%
                      </span>
                      <span className="num">{(likeCount + dislikeCount).toLocaleString("ko-KR")}명 참여</span>
                    </div>
                    {/* 막대 폭은 비율로 정해지는 값이라 인라인으로 넘긴다 */}
                    <div className="b-ratio">
                      <span className="b-ratio-l" style={{ width: `${likeRatio}%` }} />
                      <span className="b-ratio-d" style={{ width: `${100 - likeRatio}%` }} />
                    </div>
                  </>
                )}
              </div>
            </Link>
          </li>
        );
      })}
    </ul>
  );
}

/** 불러오는 동안 같은 높이로 자리를 잡아 둔다 */
export function HomeRatingsSkeleton() {
  return (
    <div aria-hidden="true" className={styles.rowSkeletons}>
      {Array.from({ length: SIZE }, (_, index) => (
        <span key={index} className={`b-skel ${styles.rtSkeleton}`} />
      ))}
    </div>
  );
}
