"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import AccuseCard from "@/app/admin/accuses/_components/AccuseCard";
import styles from "@/app/admin/accuses/_components/Accuses.module.css";
import ActionModal, { type PendingAction } from "@/app/admin/accuses/_components/ActionModal";
import type { AccuseAction } from "@/app/admin/accuses/_lib/actions";
import { actionInfo } from "@/app/admin/accuses/_lib/actions";
import type { AccuseStatus, AccuseSummary, CloseAction } from "@/app/admin/accuses/_lib/types";
import Pagination from "@/components/Pagination";
import { apiFetch } from "@/lib/api/client";
import { ApiError, toUiPage, type PageResponse } from "@/lib/api/types";

const PAGE_SIZE = 20;

type AccuseListProps = {
  /** 대상 종류 slug를 쉼표로 이은 값 */
  types: string;
  status: AccuseStatus;
  /** 처리됨 보기의 기간(일) */
  days: number;
  /** 0부터 */
  page: number;
  firstPageHref: string;
};

const keyOf = (accuse: AccuseSummary) => `${accuse.type}:${accuse.targetId}`;

// 신고 카드 목록 한 페이지.
// 처리 대기에서 처리한 카드는 바로 없애지 않고 "○○ 처리됨"으로 남긴다(무엇을 처리했는지 보이게). 다음에 불러올 때 빠진다.
// 처리한 만큼 뒤 페이지의 대상이 앞으로 당겨진다. 그대로 다음 페이지로 가면 당겨진 대상을 건너뛰므로,
// 처리한 카드가 있으면 페이지 번호 대신 다시 불러오기를 보여 준다.
// 처리됨에서 되돌리면 지금 상태가 바뀌므로 목록을 다시 받는다.
export default function AccuseList({ types, status, days, page, firstPageHref }: AccuseListProps) {
  const [result, setResult] = useState<PageResponse<AccuseSummary> | null>(null);
  const [error, setError] = useState<string | null>(null);
  /** 이 화면에서 처리한 카드 → 처리 */
  const [done, setDone] = useState<Record<string, CloseAction>>({});
  const [reloading, setReloading] = useState(false);
  const [pending, setPending] = useState<PendingAction | null>(null);
  /** 방금 한 처리를 알리는 문구 */
  const [notice, setNotice] = useState<string | null>(null);

  const load = useCallback(
    async (signal?: AbortSignal) => {
      try {
        const query = new URLSearchParams({
          types,
          status,
          days: String(days),
          page: String(page),
          size: String(PAGE_SIZE),
        });
        const loaded = await apiFetch<PageResponse<AccuseSummary>>(`/api/admin/accuses?${query}`, { signal });
        // 본문을 읽는 사이 취소됐으면(조건이 바뀜) 버린다
        if (signal?.aborted) return;
        setResult(loaded);
        // 새 목록에는 처리한 대상이 이미 빠져 있다
        setDone({});
        setError(null);
      } catch (caught) {
        if (signal?.aborted) return;
        setError(caught instanceof ApiError ? caught.message : "신고 내역을 불러오지 못했어요.");
      }
    },
    [types, status, days, page],
  );

  useEffect(() => {
    const controller = new AbortController();
    // 상태는 응답이 온 뒤에만 바꾼다
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void load(controller.signal);
    return () => controller.abort();
  }, [load]);

  async function reload() {
    setReloading(true);
    setNotice(null);
    await load();
    setReloading(false);
    window.scrollTo({ top: 0 });
  }

  function afterAction(action: AccuseAction, accuse: AccuseSummary) {
    setNotice(actionInfo(action, accuse).done);
    if (action === "confirm_auto_hide") {
      setDone((current) => ({ ...current, [keyOf(accuse)]: "hidden" }));
      return;
    }
    if (action === "unhide" || action === "unwarn" || action === "unmark_ad") {
      void load();
      return;
    }
    // 경고는 단어 단위라 같은 단어의 다른 문서 신고도 함께 닫힌다
    const closed = (result?.content ?? []).filter(
      (other) =>
        keyOf(other) === keyOf(accuse) ||
        (action === "warned" && other.type === "memes" && other.contextTitle === accuse.contextTitle),
    );
    setDone((current) => ({
      ...Object.fromEntries(closed.map((other) => [keyOf(other), action])),
      ...current,
    }));
  }

  if (error && !result) {
    return (
      <div role="alert" className="empty">
        <p className="empty-title">신고 내역을 불러오지 못했어요</p>
        <p>{error}</p>
        <button type="button" className="btn btn-secondary btn-sm" onClick={() => void load()}>
          다시 시도
        </button>
      </div>
    );
  }
  if (!result) {
    return (
      <p role="status" className="empty">
        불러오는 중...
      </p>
    );
  }

  return (
    <>
      {error && (
        <p role="alert" className="notice notice-danger">
          {error}
        </p>
      )}

      <p role="status" className={styles.notice}>
        {notice}
      </p>

      {result.content.length === 0 ? (
        <div className="empty">
          <p className="empty-title">
            {page > 0
              ? "이 페이지에는 신고가 없어요"
              : status === "open"
                ? "처리할 신고가 없어요"
                : "이 기간에 처리한 신고가 없어요"}
          </p>
          {page > 0 && (
            <Link href={firstPageHref} className="btn btn-secondary btn-sm">
              첫 페이지로
            </Link>
          )}
        </div>
      ) : (
        <>
          <p className={styles.total}>
            대상 <b className="num">{result.totalElements.toLocaleString("ko-KR")}</b>개 ·{" "}
            {status === "open" ? "신고 많은 순" : "최근 처리 순"}
          </p>
          <ul className={styles.list}>
            {result.content.map((accuse) => (
              <AccuseCard
                key={keyOf(accuse)}
                accuse={accuse}
                view={status}
                done={done[keyOf(accuse)] ?? null}
                onAction={(action) => setPending({ action, accuse })}
              />
            ))}
          </ul>
          {status === "open" && Object.keys(done).length > 0 ? (
            <div className={styles.reload}>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                disabled={reloading}
                onClick={() => void reload()}
              >
                {reloading ? "불러오는 중..." : "처리한 대상 빼고 다시 불러오기"}
              </button>
            </div>
          ) : (
            result.totalPages > 1 && (
              <Pagination currentPage={toUiPage(result.page)} totalPages={result.totalPages} />
            )
          )}
        </>
      )}

      <ActionModal
        // 처리마다 사유·오류를 처음 상태로 되돌린다
        key={pending ? `${pending.action}|${keyOf(pending.accuse)}` : "closed"}
        pending={pending}
        onClose={() => setPending(null)}
        onDone={afterAction}
      />
    </>
  );
}
