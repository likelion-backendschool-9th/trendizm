import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import LookupSearch from "@/app/lookup/_components/LookupSearch";
import styles from "@/app/lookup/page.module.css";
import Icon from "@/components/Icon";

// 와이어프레임: 밈 검색 - 입력
// 검색 방식은 두 가지다.
// - AI 검색(새로 추가): 단어만 넣으면 AI가 몇 가지를 묻고, 가장 맞는 사이트 주소 후보와 그 주소에 등록된 단어를 보여 준다.
// - 직접 검색(와이어프레임의 기존 방식): 사이트 주소와 단어를 함께 넣어 검색한다.
// 주소로 방식을 고를 수 있다: /lookup?mode=manual. 헤더 검색창은 /lookup?q=단어로 보내고, 그러면 AI 검색을 바로 시작한다.

export const metadata: Metadata = {
  title: "밈 검색",
};

export default function LookupPage() {
  return (
    <main className={`container ${styles.page}`}>
      {/* 주소의 쿼리(useSearchParams)를 읽는 부분이라 Suspense로 감싼다 */}
      <Suspense fallback={null}>
        <LookupSearch />
      </Suspense>

      <p className={styles.recents}>
        다른 사람들이 찾은 밈이 궁금하다면
        <Link href="/lookup/recents" className="section-more">
          최근 등록된 문서 보기 <Icon name="chevron-right" size={14} strokeWidth={2} />
        </Link>
      </p>
    </main>
  );
}
