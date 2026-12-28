"use client";

import { memo, useLayoutEffect, useRef, useState } from "react";
import styles from "@/app/admin/feeds/_components/Collect.module.css";
import { formatClock } from "@/app/admin/feeds/_lib/display";
import type { FeedCollectLogLine } from "@/app/admin/feeds/_lib/types";
import Icon from "@/components/Icon";

/** 맨 아래에서 이만큼 안에 있으면 맨 아래를 보고 있는 것으로 본다(px) */
const END_THRESHOLD = 24;

// 수집 단계 하나의 로그 창. 문구는 Python이 낸 그대로 보여 주고, 시각만 앞에 붙인다.
// 맨 아래를 보고 있으면 새 줄을 따라 내려가고, 위로 올려 읽는 중이면 그 자리에 둔다.
export default function CollectLog({ lines, label }: { lines: FeedCollectLogLine[]; label: string }) {
  const boxRef = useRef<HTMLDivElement>(null);
  const followRef = useRef(true);
  const [away, setAway] = useState(false);

  useLayoutEffect(() => {
    if (followRef.current) scrollToEnd(boxRef.current);
  }, [lines]);

  function onScroll() {
    const box = boxRef.current;
    if (!box) return;
    followRef.current = box.scrollHeight - box.scrollTop - box.clientHeight < END_THRESHOLD;
    setAway(!followRef.current);
  }

  return (
    <div className={styles.log}>
      {/* 줄이 계속 늘어나므로 스크린 리더가 줄마다 읽지 않게 aria-live를 끈다 */}
      <div
        ref={boxRef}
        role="log"
        aria-live="off"
        aria-label={label}
        tabIndex={0}
        className={styles.logBox}
        onScroll={onScroll}
      >
        {lines.map((line, index) => (
          <LogRow key={index} line={line} />
        ))}
      </div>
      {away && (
        <button type="button" className={`btn btn-sm btn-primary ${styles.logEnd}`} onClick={() => scrollToEnd(boxRef.current)}>
          맨 아래로
          <Icon name="chevron-down" size={14} strokeWidth={2} />
        </button>
      )}
    </div>
  );
}

function scrollToEnd(box: HTMLDivElement | null) {
  if (box) box.scrollTop = box.scrollHeight;
}

// 로그는 수천 줄까지 쌓인다. 새 줄이 와도 이미 그린 줄은 다시 그리지 않는다
const LogRow = memo(function LogRow({ line }: { line: FeedCollectLogLine }) {
  return (
    <div className={styles.logRow}>
      <span className={styles.logTime}>{formatClock(line.at)}</span>
      <span className={line.text.startsWith("[실패]") ? "text-danger" : undefined}>{line.text}</span>
    </div>
  );
});
