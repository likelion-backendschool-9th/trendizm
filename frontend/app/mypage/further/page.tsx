import FurtherForm from "@/app/mypage/_components/FurtherForm";

// 사용자화 정보 수정 (mypage/further, #189). 마이페이지 홈의 "계정 설정 > 사용자화 정보"에서 들어온다.
// 가입 직후 입력(/signup/further)과 같은 질문을 한 화면에 펼쳐 고치고 한 번에 저장한다. 와이어프레임에 없는 화면이라 가입 화면 모양을 따른다.
// 경로와 왼쪽 메뉴는 마이페이지 공통 틀(MypageShell)이 그린다. 메뉴에서는 "개인정보 설정"이 고른 것으로 보인다(app/mypage/layout.tsx의 subpages).
export default function FurtherPage() {
  return (
    <main>
      <header className="page-head">
        <div>
          <h1 className="page-title">사용자화 정보</h1>
          <p className="page-desc">추천에 쓰는 정보예요. 고르지 않은 질문은 비워 둘 수 있어요.</p>
        </div>
      </header>

      <FurtherForm />
    </main>
  );
}
