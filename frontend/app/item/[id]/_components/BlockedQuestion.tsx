"use client";

import { useState, type ReactNode } from "react";

// 내가 차단한 회원의 질문 글을 링크로 직접 열었을 때. 본문을 가리고 "그래도 보기"를 누르면 보인다.
// 목록에서는 이미 빠져 있다. 가린 상태는 이 화면에서만이고, 차단을 풀려면 마이페이지 > 차단한 회원에서 푼다.

export default function BlockedQuestion({ blocked, children }: { blocked: boolean; children: ReactNode }) {
  const [revealed, setRevealed] = useState(false);
  if (!blocked || revealed) {
    return <>{children}</>;
  }
  return (
    <div className="b-empty">
      <p>차단한 회원의 글이에요.</p>
      <button type="button" className="b-btn b-btn-sec b-btn-sm" onClick={() => setRevealed(true)}>
        그래도 보기
      </button>
    </div>
  );
}
