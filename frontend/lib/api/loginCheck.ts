"use client";

import { apiFetch } from "@/lib/api/client";
import { OPTIONAL_AUTH_HEADER } from "@/lib/api/optionalAuth";
import type { LoginMember } from "@/lib/api/types";

// 로그인했는지 확인한다(#267). 로그인했으면 회원 정보, 아니면 null을 준다. 실패해도 던지지 않고 null이다.
// - 로그인 쿠키가 하나도 없으면 Next 서버가 401 대신 200 null을 준다(OPTIONAL_AUTH_HEADER).
//   그래서 비로그인 방문자는 401도, 재발급 요청도 생기지 않는다.
// - 쿠키가 있으면 예전처럼 401 → 재발급 → 다시 보내기를 apiFetch가 한다(액세스 토큰만 만료된 회원).
// - 한 화면에서 헤더·홈 최근 밈·재발급 확인이 동시에 부르면 요청 하나를 같이 쓴다. 끝나면 비워서 다음 화면은 다시 확인한다.
// 로그인하지 않았으면 로그인 화면으로 보내야 하는 곳(글쓰기 화면 등)은 이 함수 대신 apiFetch("/api/auth/me")를 쓴다.

let pending: Promise<LoginMember | null> | null = null;

export function checkLogin(): Promise<LoginMember | null> {
  if (!pending) {
    pending = apiFetch<LoginMember | null>("/api/auth/me", {
      redirectOnUnauthorized: false,
      headers: { [OPTIONAL_AUTH_HEADER]: "1" },
    })
      .then((found) => found ?? null)
      .catch(() => null)
      .finally(() => {
        pending = null;
      });
  }
  return pending;
}
