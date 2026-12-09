import type { Metadata } from "next";
import WithdrawForm from "@/app/mypage/_components/WithdrawForm";

export const metadata: Metadata = {
  title: "회원 탈퇴",
};

// 회원 탈퇴 (mypage/withdrawal). 개인정보 설정의 "회원 탈퇴"에서 들어온다.
// 안내를 읽고 비밀번호로 본인임을 확인한 뒤 탈퇴한다. 탈퇴에 성공하면 탈퇴 완료 화면(/withdrawn)으로 간다.
// 경로와 왼쪽 메뉴는 마이페이지 공통 틀(MypageShell)이 그린다. 메뉴에서는 "개인정보 설정"이 고른 것으로 보인다(app/mypage/layout.tsx의 subpages).
export default function WithdrawalPage() {
  return (
    <main>
      <header className="page-head">
        <div>
          <h1 className="page-title">회원 탈퇴</h1>
          <p className="page-desc">탈퇴하기 전에 아래 내용을 확인해 주세요.</p>
        </div>
      </header>

      <WithdrawForm />
    </main>
  );
}
