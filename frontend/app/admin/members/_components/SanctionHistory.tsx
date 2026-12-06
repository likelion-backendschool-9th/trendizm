"use client";

import { useEffect, useState } from "react";
import { formatDateTime } from "@/app/admin/_lib/format";
import type { MemberSanction, MemberSanctionHistory } from "@/app/admin/members/_lib/types";
import styles from "@/app/admin/members/page.module.css";
import { apiFetch } from "@/lib/api/client";

// 선택한 회원의 제재 이력. 회원을 고를 때마다 받는다(부르는 쪽에서 key로 회원이나 지금 제재(sanctionId)가 바뀌면 새로 만든다).
export default function SanctionHistory({ memberId }: { memberId: number }) {
  const [history, setHistory] = useState<MemberSanctionHistory | null>(null);
  const [failed, setFailed] = useState(false);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let ignore = false;
    apiFetch<MemberSanctionHistory>(`/api/admin/members/${memberId}/sanctions`).then(
      (loaded) => {
        if (ignore) return;
        setHistory(loaded);
        // 다른 화면에 갔다 오면 상태는 남고 이력만 다시 받는다. 전에 실패했던 안내를 지운다
        setFailed(false);
      },
      () => {
        if (!ignore) setFailed(true);
      },
    );
    return () => {
      ignore = true;
    };
  }, [memberId, attempt]);

  return (
    <div className={styles.history}>
      <h4 className="field-label">
        제재 이력
        {history &&
          ` · 위반 ${history.violationCount}회${history.violationCount > 0 ? `(최근 1년 ${history.recentViolationCount}회)` : ""}`}
      </h4>
      {/* 권장 기간은 같은 사유의 최근 1년 횟수로 정한다(#186). 횟수가 있는 사유만 보인다 */}
      {history && history.recentViolationCount > 0 && (
        <p className="field-hint">
          최근 1년:{" "}
          {history.reasons
            .filter((item) => item.recentCount > 0)
            .map((item) => `${item.reasonLabel} ${item.recentCount}회`)
            .join(" · ")}
        </p>
      )}
      {failed ? (
        <p className="field-hint">
          이력을 불러오지 못했어요.{" "}
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => {
              setFailed(false);
              setAttempt(attempt + 1);
            }}
          >
            다시 시도
          </button>
        </p>
      ) : !history ? (
        <p className="field-hint">불러오는 중...</p>
      ) : history.sanctions.length === 0 ? (
        <p className="field-hint">제재받은 적이 없어요.</p>
      ) : (
        <ul className={styles.sanctions}>
          {history.sanctions.map((sanction) => (
            <li key={sanction.id}>
              <p>
                {sanction.reasonLabel} · {formatDateTime(sanction.startedAt)} ~{" "}
                {sanction.endsAt ? formatDateTime(sanction.endsAt) : "영구"} · {stateLabel(sanction)}
              </p>
              {sanction.detail && <p className={styles.sanctionDetail}>{sanction.detail}</p>}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

function stateLabel({ active, releasedAt, releaseTypeLabel }: MemberSanction) {
  if (active) return "제한 중";
  return releasedAt ? `${formatDateTime(releasedAt)} 해제(${releaseTypeLabel})` : "기간 끝남";
}
