"use client";

import { useSearchParams } from "next/navigation";
import { useEffect } from "react";

// 검색창에서 온 표시(?from=search)를 센 뒤 주소에서 지운다(#201 리뷰).
// 남겨 두면 같은 주소로 다시 그릴 때마다 인기 검색어에 다시 센다:
// - 토큰이 만료된 채 검색하면 비로그인(IP)으로 한 번, 재발급 뒤 다시 그리면서(RefreshAfterReissue) 회원으로 한 번 더 세어 한 사람이 두 명이 된다
// - 북마크·방문 기록·공유한 링크로 들어와도 검색창 검색으로 센다
// - 투표·의견 수정 뒤 다시 그릴 때마다 집계 요청이 나간다
// history.replaceState는 화면을 다시 불러오지 않고 라우터의 주소만 바꾼다(Next가 이 호출을 받아 라우터 주소를 맞춘다).
// 그래서 이후 router.refresh()는 from이 없는 주소로 요청한다. 다른 단어로 다시 검색해 from이 다시 붙어도 지우도록 주소를 보고 다시 돈다
export default function ClearSearchMark() {
  const from = useSearchParams().get("from");

  useEffect(() => {
    if (from === null) {
      return;
    }
    const url = new URL(window.location.href);
    url.searchParams.delete("from");
    window.history.replaceState(null, "", url);
  }, [from]);

  return null;
}
