"use client";

import { useEffect, useState } from "react";
import styles from "@/app/mypage/page.module.css";
import { apiFetch } from "@/lib/api/client";

// 마이페이지 첫 화면의 활동 요약(#189). 보유 포인트와 작성한 댓글 수는 GET /api/mypage로 받는다.
// 저장한 콘텐츠는 저장 기능이 아직 없어 "준비 중"으로 둔다(#13).

/** 백엔드 MypageSummary */
type MypageSummary = { pointBalance: number; commentCount: number };

export default function ActivitySummary() {
  const [summary, setSummary] = useState<MypageSummary | null>(null);
  const [failed, setFailed] = useState(false);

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
    return () => {
      active = false;
    };
  }, []);

  // 받는 중이면 빈칸, 받지 못했으면 "-"
  const value = (pick: (loaded: MypageSummary) => string) => (summary ? pick(summary) : failed ? "-" : "");
  const items = [
    { label: "보유 포인트", value: value((loaded) => `${loaded.pointBalance.toLocaleString("ko-KR")} P`) },
    { label: "저장한 콘텐츠", value: "준비 중" },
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
