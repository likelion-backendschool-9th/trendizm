"use client";

import { useEffect, useState } from "react";
import { checkLogin } from "@/lib/api/loginCheck";
import type { LoginMember } from "@/lib/api/types";

/** undefined: 확인 중(또는 확인하지 않음), null: 로그인 안 함 */
export type LoginState = LoginMember | null | undefined;

/**
 * 로그인했는지 한 번 확인한다(lib/api/loginCheck.ts). 헤더(SiteHeader)와 홈 안내 알림(IntroNotice)이 같이 쓴다.
 * enabled가 false면 요청하지 않고 undefined로 둔다.
 */
export function useLoginMember(enabled = true): LoginState {
  const [member, setMember] = useState<LoginState>(undefined);
  useEffect(() => {
    if (!enabled) {
      return;
    }
    let active = true;
    // 로그인하지 않았으면 null이다(로그인 화면으로 보내지 않는다). 액세스 토큰만 만료됐으면 재발급한 뒤 회원 정보가 온다
    void checkLogin().then((found) => {
      if (active) setMember(found);
    });
    return () => {
      active = false;
    };
  }, [enabled]);
  return member;
}
