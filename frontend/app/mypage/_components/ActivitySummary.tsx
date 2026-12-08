"use client";

import { useEffect, useState } from "react";
import styles from "@/app/mypage/page.module.css";
import { apiFetch } from "@/lib/api/client";
import type { PageResponse } from "@/lib/api/types";

// 마이페이지 첫 화면의 활동 요약(#189). 보유 포인트와 작성한 댓글 수는 GET /api/mypage로 받는다.
// 저장한 콘텐츠 수는 내 저장 목록(GET /api/saves/me)의 전체 개수로 센다(#229). 숨겨진 글도 목록에 남아 있어서 함께 센다.

/** 백엔드 MypageSummary */
type MypageSummary = { pointBalance: number; commentCount: number };

export default function ActivitySummary() {
  const [summary, setSummary] = useState<MypageSummary | null>(null);
  const [failed, setFailed] = useState(false);
  /** 저장한 콘텐츠 수. 받는 중이면 null, 받지 못했으면 -1 */
  const [savedCount, setSavedCount] = useState<number | null>(null);

  useEffect(() => {
    let active = true;
    apiFetch<MypageSummary>("/api/mypage").then(
      (loaded) => {
        if (active) setSummary(loaded);
      },
      () => {
        if (active) setFailed(true);
      },
    );
    apiFetch<PageResponse<unknown>>("/api/saves/me?page=0&size=1").then(
      (loaded) => {
        if (active) setSavedCount(loaded.totalElements);
      },
      () => {
        if (active) setSavedCount(-1);
      },
    );
    return () => {
      active = false;
    };
  }, []);

  // 받는 중이면 빈칸, 받지 못했으면 "-"
  const value = (pick: (loaded: MypageSummary) => string) => (summary ? pick(summary) : failed ? "-" : "");
  const items = [
    { label: "보유 포인트", value: value((loaded) => `${loaded.pointBalance.toLocaleString("ko-KR")} P`) },
    {
      label: "저장한 콘텐츠",
      value: savedCount === null ? "" : savedCount < 0 ? "-" : `${savedCount.toLocaleString("ko-KR")}개`,
    },
    { label: "작성한 댓글", value: value((loaded) => `${loaded.commentCount.toLocaleString("ko-KR")}개`) },
  ];

  return (
    <dl className={styles.stats} aria-busy={summary || failed ? undefined : true}>
      {items.map((item) => (
        <div key={item.label} className={`stat ${styles.stat}`}>
          <dt className="stat-label">{item.label}</dt>
          <dd className="stat-value">{item.value}</dd>
        </div>
      ))}
    </dl>
  );
}
