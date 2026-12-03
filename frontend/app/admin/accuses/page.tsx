import { Suspense } from "react";
import AdminPage from "@/app/admin/_components/AdminPage";
import AccuseBoard from "@/app/admin/accuses/_components/AccuseBoard";

// 관리자 · 신고 내역 (admin/accuses). 와이어프레임에는 없고 이슈 #100으로 만든다.
// 밈·아이템·평점에 들어온 신고를 한곳에서 보고 처리한다. 신고 누적 알림(NotificationBell)도 이 화면으로 온다.
export default function AdminAccusesPage() {
  return (
    <AdminPage
      title="신고 내역"
      current="신고 내역"
      description="신고가 들어온 게시물과 댓글을 확인하고 처리합니다. 처리하면 그 대상의 대기 신고가 모두 닫힙니다."
    >
      {/* 주소의 쿼리(useSearchParams)를 읽는 부분이라 Suspense로 감싼다 */}
      <Suspense fallback={<p className="empty">불러오는 중...</p>}>
        <AccuseBoard />
      </Suspense>
    </AdminPage>
  );
}
