"use client";

import { useEffect, useState } from "react";
import { CLOSE_ACTION_LABELS, reasonLabel, TYPE_LABELS } from "@/app/admin/accuses/_lib/types";
import { formatCount, formatDateTime } from "@/app/admin/_lib/format";
import type { AdminReceivedAccuse, AdminReceivedAccuses } from "@/app/admin/members/_lib/types";
import styles from "@/app/admin/members/page.module.css";
import { apiFetch } from "@/lib/api/client";

// 선택한 회원이 받은 신고(그 회원의 글이 신고된 것). 요약과 최신순 목록을 10건씩 더 본다.
// 다른 회원을 고르면 새로 받는다(부르는 쪽에서 key로 새로 만든다). 계정 상태를 저장해도 다시 받지 않는다.
// 요약은 처음 받은 값으로 둔다. 더 보기로 끝까지 펼쳤을 때 제목의 건수와 목록 줄 수가 같고, 요약과 목록이 같은 시점의 값이 된다.
// 요약은 단위가 둘이다: 받은 신고·처리 대기는 신고 건수, 조치·광고 표시는 글 수(한 글에 신고가 여러 건이어도 한 번).
// 목록은 높이를 제한하고 그 안에서 스크롤한다. 더 볼수록 카드 아래의 '상태 저장'이 계정 상태 선택에서 멀어지지 않게 한다.

const PAGE_SIZE = 10;

type Summary = Omit<AdminReceivedAccuses, "accuses">;

export default function ReceivedAccuses({ memberId }: { memberId: number }) {
  const [summary, setSummary] = useState<Summary | null>(null);
  const [accuses, setAccuses] = useState<AdminReceivedAccuse[]>([]);
  /** 다음에 받을 페이지. 더 없으면 null */
  const [nextPage, setNextPage] = useState<number | null>(null);
  const [failed, setFailed] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [moreFailed, setMoreFailed] = useState(false);

  useEffect(() => {
    let ignore = false;
    apiFetch<AdminReceivedAccuses>(`/api/admin/members/${memberId}/accuses?page=0&size=${PAGE_SIZE}`).then(
      (loaded) => {
        if (ignore) return;
        const { accuses: page, ...counts } = loaded;
        setSummary(counts);
        setAccuses(page.content);
        setNextPage(page.hasNext ? page.page + 1 : null);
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

  async function loadMore() {
    if (nextPage === null || loadingMore) return;
    setLoadingMore(true);
    setMoreFailed(false);
    try {
      const loaded = await apiFetch<AdminReceivedAccuses>(
        `/api/admin/members/${memberId}/accuses?page=${nextPage}&size=${PAGE_SIZE}`,
      );
      const { accuses: page } = loaded;
      // 보는 사이에 새 신고가 들어오면 페이지가 한 칸씩 밀려 이미 받은 신고가 다시 온다. id로 걸러 낸다
      setAccuses((previous) => {
        const seen = new Set(previous.map((accuse) => accuse.id));
        return [...previous, ...page.content.filter((accuse) => !seen.has(accuse.id))];
      });
      setNextPage(page.hasNext ? page.page + 1 : null);
    } catch {
      setMoreFailed(true);
    } finally {
      setLoadingMore(false);
    }
  }

  return (
    <div className={styles.history}>
      <h4 className="field-label">받은 신고{summary && ` · ${formatCount(summary.total)}건`}</h4>
      {failed ? (
        <p className="field-hint">
          받은 신고를 불러오지 못했어요.{" "}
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
      ) : !summary ? (
        <p className="field-hint">불러오는 중...</p>
      ) : summary.total === 0 ? (
        <p className="field-hint">받은 신고가 없어요.</p>
      ) : (
        <>
          <p className={`field-hint ${styles.accuseSummary}`}>
            처리 대기 {formatCount(summary.open)}건 · 조치된 글 {formatCount(summary.actioned)}개 · 광고 표시{" "}
            {formatCount(summary.adMarked)}개
          </p>
          {/* 키보드로도 스크롤할 수 있게 초점을 받는다 */}
          <div className={styles.accuseList} tabIndex={0} role="region" aria-label="받은 신고 목록">
            <ul className={styles.sanctions}>
              {accuses.map((accuse) => (
                <li key={accuse.id}>
                  <p>
                    <span className="badge">{typeLabel(accuse)}</span>{" "}
                    {reasonLabel(accuse.reason)} · {formatDateTime(accuse.createdAt)} 신고 · {statusLabel(accuse)}
                  </p>
                  {accuse.contentPreview && <p className={styles.sanctionDetail}>{accuse.contentPreview}</p>}
                </li>
              ))}
            </ul>
            {nextPage !== null && (
              <div className={styles.more}>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={loadingMore}
                  onClick={() => void loadMore()}
                >
                  {loadingMore ? "불러오는 중..." : moreFailed ? "다시 시도" : "더 보기"}
                </button>
                {moreFailed && <span className="field-hint">더 불러오지 못했어요.</span>}
              </div>
            )}
          </div>
        </>
      )}
    </div>
  );
}

// 백엔드에 대상 종류·처리 결과가 새로 생겨 이름표가 없으면 slug를 그대로 보인다(빈 칸이나 undefined를 보이지 않게)

function typeLabel({ type }: AdminReceivedAccuse) {
  return type ? (TYPE_LABELS[type] ?? type) : "알 수 없는 대상";
}

/** 처리 대기, 처리 결과와 처리 시각, 처리 결과 없이 닫힌 옛 신고는 "처리됨" */
function statusLabel({ status, closedAt }: AdminReceivedAccuse) {
  if (status === "open" || !closedAt) return "처리 대기";
  const when = formatDateTime(closedAt);
  return status === "closed" ? `처리됨(${when})` : `${CLOSE_ACTION_LABELS[status] ?? status}(${when})`;
}
