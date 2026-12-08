import type { ReactNode } from "react";
import styles from "@/app/ranking/_components/RankingHead.module.css";

// 순위 화면의 제목 줄. 순위(RankingList), 불러오는 중(RankingSkeleton), 오류(error.tsx) 화면이 같이 쓴다.
// 와이어프레임에는 제목이 보이지 않지만, 다른 화면과 같은 뼈대(.page-head)로 제목을 보인다.
// children은 제목 오른쪽(좁은 화면에서는 제목 아래)에 놓는 수집 시각이다.
export default function RankingHead({ children }: { children?: ReactNode }) {
  return (
    <header className={`page-head ${styles.head}`}>
      <div>
        <h1 className="page-title">플랫폼별 트렌드 순위</h1>
      </div>
      {/* 수집 시각 자리. 내용이 없어도(수집 전, 불러오는 중) 한 줄 높이를 남겨 아래 탭 위치가 바뀌지 않게 한다. */}
      <p className={`num ${styles.collected}`}>{children}</p>
    </header>
  );
}
