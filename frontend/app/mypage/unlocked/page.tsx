import type { Metadata } from "next";
import { Suspense } from "react";
import { UnlockedItemsPaged } from "@/app/mypage/_components/UnlockedItems";

// 열어본 아이템 (mypage/unlocked, #266). 사이드바 "내 공간 > 열어본 아이템", 마이페이지 메뉴 "열어본 아이템", 마이페이지 첫 화면 "전체 보기"에서 들어온다.
// 와이어프레임에 없는 화면이라 저장한 콘텐츠 화면처럼 10개씩 페이지 번호로 나눈다.
// 로그인이 필요한 화면이라 proxy.ts가 로그인을 확인한다(/mypage/:path*).

export const metadata: Metadata = {
  title: "열어본 아이템",
};

export default function UnlockedPage() {
  return (
    <main>
      <header className="page-head">
        <div>
          <h1 className="page-title">열어본 아이템</h1>
          <p className="page-desc">100P로 열어 본 추천 아이템이에요. 한 번 연 아이템은 다시 결제하지 않고 볼 수 있어요.</p>
        </div>
      </header>

      {/* 주소의 ?page=를 읽어서(useSearchParams) Suspense로 감싼다 */}
      <Suspense fallback={<p className="empty">불러오는 중...</p>}>
        <UnlockedItemsPaged />
      </Suspense>
    </main>
  );
}
