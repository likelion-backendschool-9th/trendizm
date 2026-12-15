import type { Metadata } from "next";
import BlockList from "@/app/mypage/_components/BlockList";

// 차단한 회원 (mypage/blocks). 트렌드 아이템에서 차단한 회원을 보고 차단을 푼다.
// 왼쪽 메뉴에서는 "개인정보 설정"이 고른 것으로 보인다(app/mypage/layout.tsx의 subpages).
// 로그인이 필요한 화면이라 proxy.ts가 로그인을 확인한다(/mypage/:path*).

export const metadata: Metadata = {
  title: "차단한 회원",
};

export default function BlocksPage() {
  return (
    <main>
      <header className="page-head">
        <div>
          <h1 className="page-title">차단한 회원</h1>
          <p className="page-desc">
            트렌드 아이템에서 차단한 회원이에요. 차단한 회원의 질문 글·추천 아이템은 보이지 않고, 댓글은 가려져요.
          </p>
        </div>
      </header>

      <BlockList />
    </main>
  );
}
