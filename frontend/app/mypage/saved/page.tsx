import type { Metadata } from "next";
import { Suspense } from "react";
import SavedList from "@/app/mypage/_components/SavedList";
import styles from "@/app/mypage/saved/page.module.css";
import Icon from "@/components/Icon";

// 와이어프레임: 저장한 콘텐츠 (mypage/saved, #229). 로그인이 필요하다(proxy.ts).
// 트렌드 아이템 질문 글·호불호 평점 콘텐츠·밈 문서에서 "저장"을 누르면 여기에 모인다. 밈은 따로 화면을 두지 않고 "밈" 탭(?type=meme)으로 본다.
// 목록·걸러 보기·페이지는 SavedList(클라이언트)가 부른다. 정렬은 최근 저장한 순 하나라 고르는 칸을 두지 않는다.

export const metadata: Metadata = {
  title: "저장한 콘텐츠",
};

export default function SavedPage() {
  return (
    <main>
      <header className="page-head">
        <div>
          <h1 className="page-title">저장한 콘텐츠</h1>
          <p className="page-desc">
            관심 있는 트렌드·평점 콘텐츠와 밈을 다시 확인할 수 있습니다.
          </p>
        </div>
      </header>

      <section aria-label="저장 안내" className={`panel ${styles.summary}`}>
        <span aria-hidden className={styles.summaryIcon}>
          <Icon name="bookmark" />
        </span>
        <div>
          <h2 className={styles.summaryTitle}>최근 저장한 순서대로 보여 드려요</h2>
          <p className={styles.summaryDesc}>
            콘텐츠를 선택하면 상세 화면으로 이동합니다. 숨겨지거나 지워진 글은 &quot;볼 수 없는 글&quot;로 남아요.
          </p>
        </div>
      </section>

      {/* 주소의 ?type=·?page=를 읽어서(useSearchParams) Suspense로 감싼다 */}
      <Suspense fallback={<p className="empty">불러오는 중...</p>}>
        <SavedList />
      </Suspense>
    </main>
  );
}
