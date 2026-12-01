import styles from "@/app/lookup/_components/SourceCard.module.css";
import Icon from "@/components/Icon";

// 밈 검색 - 결과·의견 상세의 "콘텐츠 정보": 단어가 나온 콘텐츠의 썸네일과 제목·주소·단어.
// 위에 썸네일, 아래에 정보를 놓는다. 넓은 화면에서는 화면 왼쪽 칸에 들어가 좁게 보인다(배치는 [slug]/page.module.css).

// TODO(lookup): 검색 결과 API가 생기면 응답의 콘텐츠 정보를 쓴다.
const CONTENT = {
  title: "컨텐츠 제목",
  siteUrl: "video.example.com/watch/01",
};

export default function SourceCard({ word, className }: { word: string; className?: string }) {
  return (
    <section aria-label="콘텐츠 정보" className={className ? `card ${styles.source} ${className}` : `card ${styles.source}`}>
      {/* TODO: 부가 기능으로 들어온 경우 확대 화면에서 단어를 테두리로 강조 */}
      <div className={`thumb ratio-16x9 ${styles.screenshot}`}>
        <Icon name="image" size={28} />
        <p>썸네일 또는 페이지 스크린샷</p>
      </div>
      <dl className={styles.info}>
        <div>
          <dt>컨텐츠 제목</dt>
          <dd>{CONTENT.title}</dd>
        </div>
        <div>
          <dt>사이트 주소</dt>
          {/* 출처는 포인트 색(파랑)으로 구분한다 */}
          <dd className={`text-blue ${styles.site}`}>{CONTENT.siteUrl}</dd>
        </div>
        <div>
          <dt>확인이 필요한 단어</dt>
          <dd className="text-violet">{word}</dd>
        </div>
      </dl>
    </section>
  );
}
