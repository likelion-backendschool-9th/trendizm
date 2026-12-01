import styles from "@/app/rating/_components/RatingLoading.module.css";

type RatingLoadingProps = {
  /** list: 목록(/rating, /rating/cate/...), detail: 상세(/rating/[id]/like·dislike) */
  variant: "list" | "detail";
};

// 평점 화면을 불러오는 동안 보여 주는 자리 표시. 목록·상세 페이지의 Suspense fallback이 쓴다. 와이어프레임에는 없다.
// 실제 화면과 같은 자리에 회색 상자를 놓아, 내용이 들어올 때 화면이 덜 밀리게 한다.
// 회색 상자는 꾸밈이라 스크린 리더에서 빼고(aria-hidden), "불러오는 중..."만 읽게 한다.
export default function RatingLoading({ variant }: RatingLoadingProps) {
  return (
    <main className="b-page b-page-wide" aria-busy="true">
      <div className={`b-wrap ${variant === "list" ? "b-wrap-list" : "b-wrap-read"} ${styles.wrap}`}>
        <p role="status" className="sr-only">
          불러오는 중...
        </p>
        {variant === "list" ? (
          <div aria-hidden className={styles.body}>
            <span className={`b-skel ${styles.pageTitle}`} />
            <div className={styles.cats}>
              {Array.from({ length: 7 }, (_, index) => (
                <span key={index} className={`b-skel ${styles.cat}`} />
              ))}
            </div>
            {Array.from({ length: 3 }, (_, index) => (
              <div key={index} className={styles.card}>
                <span className={`b-skel ${styles.poster}`} />
                <div className={styles.lines}>
                  <span className={`b-skel ${styles.lineShort}`} />
                  <span className={`b-skel ${styles.lineTitle}`} />
                  <span className={`b-skel ${styles.line}`} />
                </div>
              </div>
            ))}
          </div>
        ) : (
          <div aria-hidden className={styles.body}>
            <span className={`b-skel ${styles.lineShort}`} />
            <div className={`${styles.card} ${styles.cardDetail}`}>
              <span className={`b-skel ${styles.poster}`} />
              <div className={styles.lines}>
                <span className={`b-skel ${styles.pageTitle}`} />
                <span className={`b-skel ${styles.lineShort}`} />
                <span className={`b-skel ${styles.block}`} />
                <span className={`b-skel ${styles.line}`} />
              </div>
            </div>
            <span className={`b-skel ${styles.block}`} />
          </div>
        )}
        <div className="b-loading" aria-hidden>
          <i />
          <i />
          <i />
        </div>
      </div>
    </main>
  );
}
