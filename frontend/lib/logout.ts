import { apiFetch } from "@/lib/api/client";

/**
 * 로그아웃한 뒤 홈으로 전체 이동한다. 헤더와 마이페이지 메뉴가 같이 쓴다.
 * - 화면 상태(로그인 여부, 알림 SSE 연결)도 비우도록 router.push 대신 전체 이동을 한다.
 * - 요청이 실패해도 이동한다(Next 서버에 닿지 못했거나 403). 그때는 쿠키가 남아 있어 다시 로그인 상태로 보인다.
 *   실패는 의도한 동작이라 catch로 받아 버린다. 받지 않으면 부르는 쪽(void logout())에서 처리되지 않은 오류로 남는다.
 * - 미리 불러오기(prefetch)로 실행되지 않게 링크가 아니라 버튼의 클릭에서만 부른다.
 */
export async function logout() {
  try {
    await apiFetch("/api/auth/logout", { method: "POST" });
  } catch {
    // 실패해도 홈으로 이동한다(위 설명)
  } finally {
    // eslint-disable-next-line @next/next/no-location-assign-relative-destination
    window.location.assign("/");
  }
}
