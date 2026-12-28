"use client";

import { useEffect, useState } from "react";
import styles from "@/app/lookup/_components/CopyTitleButton.module.css";
import Icon from "@/components/Icon";

type CopyTitleButtonProps = {
  title: string;
};

/** 결과를 보여 주는 시간(ms). 공용 토스트(BToast)와 같다 */
const RESULT_MS = 1800;

// 컨텐츠 제목을 클립보드에 복사한다(PR #343 리뷰).
// - 성공하면 버튼 왼쪽에 완료 아이콘을 잠깐 보인다. 실패하면 그 자리에 짧은 문구를 보인다.
// - 아이콘은 화면 낭독기가 읽지 않으므로(aria-hidden), 결과 문장은 눈에 보이지 않는 알림 영역(role="status", .sr-only)에 넣어 읽게 한다.
export default function CopyTitleButton({ title }: CopyTitleButtonProps) {
  // 연달아 눌러도 다시 나타나게 번호를 같이 둔다
  const [result, setResult] = useState<{ id: number; ok: boolean } | null>(null);

  useEffect(() => {
    if (!result) return;
    const timer = window.setTimeout(() => setResult(null), RESULT_MS);
    return () => window.clearTimeout(timer);
  }, [result]);

  async function copy() {
    let ok: boolean;
    try {
      await navigator.clipboard.writeText(title);
      ok = true;
    } catch {
      ok = false;
    }
    setResult((previous) => ({ id: (previous?.id ?? 0) + 1, ok }));
  }

  return (
    <span className={styles.wrap}>
      {result?.ok && <Icon key={result.id} name="circle-check-big" size={16} className={styles.done} />}
      {result && !result.ok && <span className={styles.failed}>복사하지 못했어요</span>}
      <button type="button" onClick={copy} className="btn btn-ghost btn-sm">
        제목 복사
      </button>
      {/* 알림 영역은 처음부터 두고 내용만 바꿔야 화면 낭독기가 읽는다 */}
      <span role="status" className="sr-only">
        {result && (result.ok ? "제목을 복사했어요" : "복사하지 못했어요. 제목을 직접 선택해 복사해 주세요")}
      </span>
    </span>
  );
}
