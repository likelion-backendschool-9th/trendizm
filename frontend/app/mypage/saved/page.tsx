import Icon from "@/components/Icon";
import Pagination from "@/components/Pagination";
import SavedContentCard, {
  type SavedContent,
} from "@/app/mypage/_components/SavedContentCard";
import styles from "@/app/mypage/saved/page.module.css";

// 와이어프레임: 저장한 콘텐츠 (mypage/saved)

const TOTAL_COUNT = 12;

const SAVED_CONTENTS: SavedContent[] = [
  {
    type: "trend",
    id: 1,
    category: "양말",
    title: "양말 추천해주세요ㅠㅠ",
    summary:
      "세련된 스타일의 화이트 계열 양말을 찾고 있어요. 따뜻하고 폭신한 소재를 선호합니다.",
    commentCount: 2,
    recommendedItem: {
      image: "/images/item/socks.jpg",
      name: "하얀색 양말",
      price: "10,000원",
    },
  },
  {
    type: "rating",
    id: 1,
    title: "컨텐츠 제목",
    meta: "2026.10.28 · 방영중 · 시즌 2",
    likeRatio: 72,
    dislikeRatio: 28,
  },
  {
    type: "trend",
    id: 2,
    category: "양말",
    title: "화이트 양말 코디 트렌드",
    summary: "최근 인기 있는 양말 스타일링과 상품을 모아봤어요.",
    commentCount: 2,
    recommendedItem: {
      image: "/images/item/socks.jpg",
      name: "하얀색 양말",
      price: "10,000원",
    },
  },
];

const FILTERS = ["전체", "트렌드 아이템", "호불호 평점"];

export default function SavedPage() {
  return (
    <main>
      <header className="page-head">
        <div>
          <h1 className="page-title">저장한 콘텐츠</h1>
          <p className="page-desc">
            관심 있는 트렌드와 평점 콘텐츠를 다시 확인할 수 있습니다.
          </p>
        </div>
      </header>

      <section aria-label="저장 요약" className={`panel ${styles.summary}`}>
        <span aria-hidden className={styles.summaryIcon}>
          <Icon name="bookmark" />
        </span>
        <div>
          <h2 className={styles.summaryTitle}>
            저장한 콘텐츠 {TOTAL_COUNT}개
          </h2>
          <p className={styles.summaryDesc}>
            저장한 순서대로 표시됩니다. 콘텐츠를 선택하면 상세 화면으로
            이동합니다.
          </p>
        </div>
      </section>

      <section className={styles.listSection}>
        {/* TODO: 필터, 정렬 연결 */}
        {/* 목록 위 도구 줄: 제목과 개수 옆에 정렬, 그 아래에 걸러 보기 알약을 둔다. */}
        <header className={styles.listHead}>
          <h2 className="section-title">저장 목록</h2>
          <p className={`num ${styles.count}`}>{TOTAL_COUNT}개</p>
          <select
            name="sort"
            defaultValue="latest"
            aria-label="정렬"
            className={`select select-sm ${styles.sort}`}
          >
            <option value="latest">최신 저장순</option>
          </select>
        </header>
        <div className={`chip-scroll ${styles.filters}`}>
          {FILTERS.map((filter, index) => (
            <button
              key={filter}
              type="button"
              aria-pressed={index === 0}
              className="chip"
            >
              {filter}
            </button>
          ))}
        </div>

        <div className={`card list-divided ${styles.list}`}>
          {SAVED_CONTENTS.map((content) => (
            <SavedContentCard
              key={`${content.type}-${content.id}`}
              content={content}
            />
          ))}
        </div>

        <p className={`num ${styles.range}`}>
          1–{SAVED_CONTENTS.length} / {TOTAL_COUNT}개
        </p>
        {/* TODO: 실제 현재 페이지 연결 */}
        <Pagination
          currentPage={1}
          totalPages={Math.ceil(TOTAL_COUNT / SAVED_CONTENTS.length)}
        />
      </section>
    </main>
  );
}
