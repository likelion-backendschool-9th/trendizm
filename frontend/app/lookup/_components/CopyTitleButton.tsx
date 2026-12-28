"use client";

import { useEffect, useState } from "react";
import styles from "@/app/lookup/_components/CopyTitleButton.module.css";

type CopyTitleButtonProps = {
  title: string;
};

/** 말풍선이 떠 있는 시간(ms). 공용 토스트(BToast)와 같다 */
const BUBBLE_MS = 1800;

// 컨텐츠 제목을 클립보드에 복사한다. 결과는 화면 아래 토스트 대신 버튼 바로 아래 말풍선으로 알린다(PR #343 리뷰).
// 화면 아래 가운데 토스트는 넓은 화면에서 왼쪽 칸의 버튼과 겹쳐 보여, 누른 곳 가까이에서 알려 준다.
export default function CopyTitleButton({ title }: CopyTitleButtonProps) {
  // 같은 문구를 연달아 띄워도 다시 나타나게 번호를 같이 둔다
  const [bubble, setBubble] = useState<{ id: number; message: string } | null>(null);

  useEffect(() => {
    if (!bubble) return;
    const timer = window.setTimeout(() => setBubble(null), BUBBLE_MS);
    return () => window.clearTimeout(timer);
  }, [bubble]);

  async function copy() {
    let message: string;
    try {
      await navigator.clipboard.writeText(title);
      message = "제목을 복사했어요";
    } catch {
      message = "복사하지 못했어요. 제목을 직접 선택해 복사해 주세요";
    }
    setBubble((previous) => ({ id: (previous?.id ?? 0) + 1, message }));
  }

  return (
    <span className={styles.wrap}>
      <button type="button" onClick={copy} className="btn btn-ghost btn-sm">
        제목 복사
      </button>
      {/* 화면 낭독기가 알림을 읽도록 알림 영역은 처음부터 두고, 내용만 바꾼다 */}
      <span role="status">
        {bubble && (
          <span key={bubble.id} className={styles.bubble}>
            {bubble.message}
          </span>
        )}
      </span>
    </span>
  );
}
