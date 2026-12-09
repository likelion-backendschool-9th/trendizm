import type { Metadata } from "next";
import RecentMemes from "@/app/mypage/_components/RecentMemes";

// 최근 본 밈 (mypage/recent, #194). 사이드바 "내 공간 > 최근 본 밈"과 마이페이지 첫 화면 "최근 본 밈 > 전체 보기"에서 들어온다.
// 와이어프레임에 없는 화면이라 마이페이지 목록 화면 모양을 따른다. 왼쪽 메뉴에서는 "내 활동"이 고른 것으로 보인다(app/mypage/layout.tsx의 subpages).
// 로그인이 필요한 화면이라 proxy.ts가 로그인을 확인한다(/mypage/:path*).

/** 한 번에 보여 주는 최대 수. 백엔드가 받는 최대값(20)과 같다 */
const SIZE = 20;

export const metadata: Metadata = {
  title: "최근 본 밈",
};

export default function RecentPage() {
  return (
    <main>
      <header className="page-head">
        <div>
          <h1 className="page-title">최근 본 밈</h1>
          <p className="page-desc">최근에 본 밈 문서를 최신순으로 {SIZE}개까지 보여 드려요. 90일이 지난 기록은 지워져요.</p>
        </div>
      </header>

      <RecentMemes size={SIZE} />
    </main>
  );
}
