"use client";

import type { ReactNode } from "react";
import { apiFetch } from "@/lib/api/client";

// 피드 영상 한 칸의 링크. 원래 게시물(sourceUrl)을 새 탭으로 연다.
// 로그인했으면 누른 것을 기록한다(POST /api/feeds/{id}/clicks). 서버가 모아 두었다가 회원 클러스터(키워드)를 다시 계산한다.
// 기록은 기다리지 않고, 실패해도(로그인 만료 포함) 알리지 않는다. 링크는 그대로 열린다.
// 주소가 없으면(http·https가 아님) 링크 없이 내용만 그린다.
export default function FeedLink({
  feedId,
  href,
  recordClick,
  className,
  children,
}: {
  feedId: number;
  href: string | null;
  /** 로그인했을 때만 true. 비로그인은 클릭 기록이 401이라 부르지 않는다 */
  recordClick: boolean;
  className?: string;
  children: ReactNode;
}) {
  if (!href) {
    return <div className={className}>{children}</div>;
  }

  function record() {
    if (recordClick) {
      apiFetch(`/api/feeds/${feedId}/clicks`, { method: "POST", redirectOnUnauthorized: false }).catch(() => {});
    }
  }

  return (
    <a
      href={href}
      target="_blank"
      rel="noopener noreferrer"
      className={className}
      onClick={record}
      // 휠 클릭(새 탭으로 열기)도 센다
      onAuxClick={(event) => {
        if (event.button === 1) {
          record();
        }
      }}
    >
      {children}
    </a>
  );
}
