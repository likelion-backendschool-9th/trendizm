import RankingHead from "@/app/ranking/_components/RankingHead";
import styles from "@/app/ranking/_components/RankingSkeleton.module.css";

// 자리 표시 개수. 실제 화면의 플랫폼 탭·카테고리·순위 개수와 비슷하게 둔다.
const PLATFORM_COUNT = 5;
const CATEGORY_COUNT = 7;
const RANK_COUNT = 10;
const CARD_COUNT = 4;

// 순위를 불러오는 동안 보여 주는 자리 표시. 순위 주소 세 곳(/ranking, /ranking/[platform], /ranking/[platform]/[category])의
// Suspense fallback이 쓴다. 와이어프레임에는 없다.
// 실제 화면(RankingList)과 같은 자리에 비슷한 높이의 상자를 놓아, 내용이 들어올 때 화면이 덜 밀리게 한다.
// 회색 상자는 꾸밈이라 스크린 리더에서 빼고(aria-hidden), "불러오는 중..."만 읽게 한다.
export default function RankingSkeleton() {
  return (
    <main className="page container" aria-busy="true">
      <RankingHead />
      <p role="status" className="sr-only">
        불러오는 중...
      </p>

      <div aria-hidden="true">
        <div className={styles.tabs}>
          {Array.from({ length: PLATFORM_COUNT }, (_, index) => (
            <span key={index} className={`skeleton ${styles.tab}`} />
          ))}
        </div>
        <div className={styles.chips}>
          {Array.from({ length: CATEGORY_COUNT }, (_, index) => (
            <span key={index} className={`skeleton ${styles.chip}`} />
          ))}
        </div>
        <div className={`panel ${styles.board}`}>
          {Array.from({ length: RANK_COUNT }, (_, index) => (
            <span key={index} className={styles.boardItem}>
              <span className={`skeleton ${styles.boardBar}`} />
            </span>
          ))}
        </div>
        <div className={styles.cards}>
          {Array.from({ length: CARD_COUNT }, (_, index) => (
            <div key={index} className={`card ${styles.card}`}>
              <span className={`skeleton ${styles.cardTitle}`} />
            </div>
          ))}
        </div>
      </div>
    </main>
  );
}
