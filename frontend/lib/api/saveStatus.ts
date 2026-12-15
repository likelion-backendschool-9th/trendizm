// 서버 컴포넌트에서 저장 버튼(components/SaveButton)의 처음 상태를 받는다(#229).
// GET {path}(예: /api/items/42/saved)를 보는 사람 기준으로 부른다(fetchAsViewer: 로그인 쿠키가 있으면 같이 보내고, 401이면 비로그인으로 다시 부른다).
// 저장 여부는 화면의 부가 정보라서, 받지 못해도 화면 전체를 오류로 만들지 않고 "저장 안 함"(false)으로 둔다.

import { unstable_rethrow } from "next/navigation";
import { fetchAsViewer } from "./viewer";

export async function fetchSaved(path: string): Promise<boolean> {
  try {
    return (await fetchAsViewer<{ saved: boolean }>(path)).saved;
  } catch (error) {
    // Next가 렌더링을 미루려고 던지는 신호는 삼키지 않고 다시 던진다
    unstable_rethrow(error);
    return false;
  }
}
