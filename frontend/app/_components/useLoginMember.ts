"use client";

import { useEffect, useState } from "react";
import { apiFetch } from "@/lib/api/client";
import type { LoginMember } from "@/lib/api/types";

/** undefined: 확인 중(또는 확인하지 않음), null: 로그인 안 함 */
export type LoginState = LoginMember | null | undefined;

/**
 * 로그인했는지 /api/auth/me로 한 번 확인한다. 헤더(SiteHeader)와 홈 안내 알림(IntroNotice)이 같이 쓴다.
 * enabled가 false면 요청하지 않고 undefined로 둔다.
 */
export function useLoginMember(enabled = true): LoginState {
  const [member, setMember] = useState<LoginState>(undefined);
  useEffect(() => {
    if (!enabled) {
      return;
    }
    let active = true;
    // 401이면 apiFetch가 한 번 재발급해 보고, 그래도 안 되면 로그인 안 한 것으로 본다(로그인 화면으로 보내지 않는다)
    apiFetch<LoginMember>("/api/auth/me", { redirectOnUnauthorized: false })
      .then((found) => active && setMember(found))
      .catch(() => active && setMember(null));
    return () => {
      active = false;
    };
  }, [enabled]);
  return member;
}
