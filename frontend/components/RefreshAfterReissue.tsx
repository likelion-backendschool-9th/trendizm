"use client";

import { useRouter } from "next/navigation";
import { useEffect } from "react";
import { checkLogin } from "@/lib/api/loginCheck";

// 서버가 화면을 액세스 토큰 없이(로그인하지 않은 사람 기준으로) 그렸을 때 페이지에 넣는다(lib/api/viewer.ts의 renderedAsGuest).
// 브라우저에서 로그인을 확인한다(lib/api/loginCheck.ts). 액세스 토큰만 만료됐으면 apiFetch가 재발급하고 다시 부른다.
// - 성공하면 액세스 토큰만 만료됐던 것이라(지금은 새 토큰이 있음) 화면을 다시 그려서 연 아이템·내 후기·공감 여부 등이 바로 보이게 한다.
// - 로그인하지 않았으면(쿠키가 없음, 리프레시 토큰도 만료) 로그인하지 않은 화면을 그대로 둔다.
// 헤더도 같은 확인을 하지만, 동시에 부르면 checkLogin이 요청 하나로 묶는다.
// 다시 그린 뒤에도 이 컴포넌트가 그대로 남아 있으면 effect가 다시 돌지 않아 반복되지 않는다.
export default function RefreshAfterReissue() {
  const router = useRouter();

  useEffect(() => {
    let active = true;
    void checkLogin().then((member) => {
      if (active && member) {
        router.refresh();
      }
    });
    return () => {
      active = false;
    };
  }, [router]);

  return null;
}
