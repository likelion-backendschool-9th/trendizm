import Link from "next/link";
import AdminReissue from "@/app/admin/_components/AdminReissue";
import { ApiError } from "@/lib/api/types";

// 관리자 목록을 서버에서 불러오다 실패했을 때 보일 내용. 목록을 부르는 서버 컴포넌트의 catch에서 쓴다.
// - 서버 오류·네트워크 오류: 그대로 던져 app/error.tsx("다시 시도")를 보인다
// - 401: 쿠키는 있는데 토큰이 무효인 경우다. 브라우저에서 재발급하고 다시 그린다(AdminReissue)
// - 403: 관리자가 아님, 그 밖의 4xx: 검색어나 주소의 값이 잘못됨
// path는 조건 없는 화면 주소("조건 지우기")다.
export function adminLoadError(error: unknown, path: string) {
  if (!(error instanceof ApiError) || error.status === 0 || error.status >= 500) {
    throw error;
  }
  if (error.status === 401) {
    return <AdminReissue />;
  }

  const forbidden = error.status === 403;
  return (
    <div role="alert" className="empty">
      <p className="empty-title">{forbidden ? "관리자만 볼 수 있어요" : "목록을 불러오지 못했어요"}</p>
      <p>{forbidden ? "관리자 계정으로 로그인해 주세요." : "검색어나 주소를 확인해 주세요."}</p>
      {!forbidden && (
        <Link href={path} className="btn btn-secondary btn-sm">
          조건 지우기
        </Link>
      )}
    </div>
  );
}
