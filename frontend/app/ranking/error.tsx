"use client";

import RankingHead from "@/app/ranking/_components/RankingHead";
import styles from "@/app/ranking/error.module.css";
import Icon from "@/components/Icon";

// 순위를 불러오지 못했을 때(백엔드 오류, 연결 실패) 보여 주는 화면. 와이어프레임에는 없다.
// 이 파일이 없으면 Next의 기본 오류 화면이 뜬다. /ranking 아래 세 주소가 같이 쓴다.
// 없는 플랫폼·카테고리는 notFound()로 404 화면이 뜨므로 여기로 오지 않는다.
// 다시 시도(retry)를 누르면 Next가 이 구간의 데이터를 다시 불러와 그린다.
export default function RankingError({ retry }: { error: unknown; retry: () => void }) {
  return (
    <main className="page container">
      <RankingHead />
      <div role="alert" className={`notice notice-danger ${styles.notice}`}>
        <Icon name="alert" size={18} />
        <p>순위를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.</p>
        <button type="button" className={`btn btn-secondary ${styles.retry}`} onClick={() => retry()}>
          <Icon name="refresh" size={16} /> 다시 시도
        </button>
      </div>
    </main>
  );
}
