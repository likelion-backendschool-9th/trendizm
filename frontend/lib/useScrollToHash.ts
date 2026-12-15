"use client";

import { useEffect } from "react";

/**
 * 주소의 #이 이 id면, 화면을 그린 뒤 그 자리로 옮긴다.
 * 상세 화면은 스트리밍(Suspense)으로 나중에 그려지는 칸이 있어서, 로그인 뒤 "/item/1#comments"로 돌아와도
 * 브라우저가 처음 읽을 때 그 칸을 찾지 못해 맨 위에 머문다. 칸이 그려진 다음 프레임에 직접 옮긴다.
 * 쓰는 곳: 질문 상세의 댓글(#comments)·추천 아이템(#recommendations), 평점 상세의 후기 폼(#review-form). LoginPrompt의 anchor와 짝이다
 */
export function useScrollToHash(id: string) {
  useEffect(() => {
    if (window.location.hash !== `#${id}`) return;
    const frame = requestAnimationFrame(() => document.getElementById(id)?.scrollIntoView({ block: "start" }));
    return () => cancelAnimationFrame(frame);
  }, [id]);
}
