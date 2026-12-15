"use client";

import { useEffect, useState } from "react";
import { apiFetch } from "@/lib/api/client";

// 서버가 목록을 불러오다 401을 받았을 때(쿠키는 있는데 토큰이 무효) 목록 자리에 그린다.
// /api/auth/me를 부르면 apiFetch가 토큰을 재발급한다. 성공하면 새로고침하고, 로그인이 풀렸으면 로그인 화면으로 간다.
// 드문 경우라, 화면을 이동하는 중이어도 확실하게 다시 그리도록 전체 새로고침을 쓴다.
// 서버에서 /api/auth/session으로 보내면 안 된다. 헤더도 같은 순간에 재발급하는데 리프레시 토큰은 한 번만 쓸 수 있어서,
// 로그인돼 있는데도 로그인 화면으로 가는 일이 생긴다. apiFetch는 같은 탭의 재발급을 한 번으로 묶는다.
export default function AdminReissue() {
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let active = true;
    apiFetch("/api/auth/me")
      .then(() => {
        if (active) window.location.reload();
      })
      .catch(() => {
        if (active) setFailed(true);
      });
    return () => {
      active = false;
    };
  }, []);

  return failed ? (
    <div role="alert" className="empty">
      <p className="empty-title">로그인을 확인하지 못했어요</p>
      <button type="button" className="btn btn-secondary btn-sm" onClick={() => window.location.reload()}>
        다시 시도
      </button>
    </div>
  ) : (
    <p role="status" className="empty">
      불러오는 중...
    </p>
  );
}
