"use client";

import { useRouter } from "next/navigation";
import { useRef, useState, useTransition, type ReactNode } from "react";
import { AdminNotice, AdminStatus } from "@/app/admin/components/AdminParts";
import { useRefreshFocus } from "@/app/admin/components/useRefreshFocus";
import { formatCount } from "@/app/admin/_lib/format";
import styles from "@/app/admin/feeds/_components/Feeds.module.css";
import { MAX_CLUSTER_SELECTION, type ClusterOpenFilter } from "@/app/admin/feeds/_lib/query";
import type { AdminCluster } from "@/app/admin/feeds/_lib/types";
import Modal from "@/components/Modal";
import Pagination from "@/components/Pagination";
import { apiFetch } from "@/lib/api/client";
import { ApiError, toUiPage, type PageResponse } from "@/lib/api/types";

// 클러스터 표. 이 페이지에서 고른 것은 기존 API로, 조건에 맞는 전체는 확인 후 한 번에 바꾼다.
export default function ClusterTable({
  clusters,
  empty,
  filter,
}: {
  clusters: PageResponse<AdminCluster>;
  empty: ReactNode;
  filter: { open: ClusterOpenFilter; query: string };
}) {
  const router = useRouter();
  const [refreshing, startRefresh] = useTransition();
  const openRef = useRef<HTMLButtonElement>(null);
  const closeRef = useRef<HTMLButtonElement>(null);
  const actionRef = useRef<HTMLButtonElement>(null);
  const titleRef = useRef<HTMLHeadingElement>(null);
  const emptyRef = useRef<HTMLDivElement>(null);
  const [selected, setSelected] = useState<number[]>([]);
  const [allAcross, setAllAcross] = useState(false);
  const [confirming, setConfirming] = useState<"open" | "close" | null>(null);
  const [submitting, setSubmitting] = useState<"open" | "close" | null>(null);
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");
  const ids = clusters.content.map((cluster) => cluster.id);
  const picked = selected.filter((id) => ids.includes(id));
  const allPicked = ids.length > 0 && (allAcross || picked.length === ids.length);
  const busy = submitting !== null || refreshing;
  const tooMany = !allAcross && picked.length > MAX_CLUSTER_SELECTION;
  const selectionCount = allAcross ? clusters.totalElements : picked.length;
  const label = filterLabel(filter.open, filter.query);
  // 전체를 골랐을 때 바뀔 것이 없는 조합(공개만 보며 [공개로], 비공개만 보며 [비공개로])은 버튼을 끈다
  const nothingToChange = (mode: "open" | "close") =>
    allAcross && (mode === "open" ? filter.open === "public" : filter.open === "private");
  const armFocus = useRefreshFocus(refreshing, clusters.content[0]?.id, actionRef, titleRef, emptyRef);

  function toggle(id: number) {
    setAllAcross(false);
    setSelected((current) => {
      const base = allAcross ? ids : current;
      return base.includes(id) ? base.filter((item) => item !== id) : [...base, id];
    });
  }

  function togglePage() {
    setAllAcross(false);
    setSelected(allPicked ? [] : ids);
  }

  function ask(mode: "open" | "close") {
    if (busy || selectionCount === 0 || tooMany) return;
    if (allAcross) {
      setConfirming(mode);
      return;
    }
    void change(mode);
  }

  async function change(mode: "open" | "close") {
    actionRef.current = mode === "open" ? openRef.current : closeRef.current;
    const focusId = clusters.content[0]?.id;
    setSubmitting(mode);
    setError("");
    try {
      const changed = await apiFetch<AdminCluster[]>(`/api/admin/feeds/clusters/${mode}`, {
        method: "POST",
        body: { clusterIds: picked },
      });
      setSelected([]);
      setNotice(`클러스터 ${changed.length}개를 ${mode === "open" ? "공개" : "비공개"}로 바꿨어요.`);
      if (focusId !== undefined) armFocus(focusId);
      startRefresh(() => router.refresh());
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : "클러스터를 바꾸지 못했어요. 잠시 후 다시 시도해 주세요.");
    } finally {
      setSubmitting(null);
    }
  }

  async function applyAll() {
    if (confirming === null) return;
    const mode = confirming;
    actionRef.current = mode === "open" ? openRef.current : closeRef.current;
    const focusId = clusters.content[0]?.id;
    setSubmitting(mode);
    setError("");
    try {
      const result = await apiFetch<{ changed: number }>(`/api/admin/feeds/clusters/${mode}-all`, {
        method: "POST",
        body: {
          public: filter.open === "public" ? true : filter.open === "private" ? false : null,
          query: filter.query || null,
          // 화면에서 본 전체 개수. 그사이 목록이 바뀌었으면 서버가 409(FEED_CLUSTER_LIST_CHANGED)로 막는다(#315 리뷰)
          expectedTotal: clusters.totalElements,
        },
      });
      // 몇 개만 바꿀 때(change)처럼 선택을 비운다. 남겨 두면 "이 페이지 n개를 골랐어요"가 다시 떠서,
      // 이어서 누른 [비공개로]가 방금 바꾼 클러스터를 되돌린다. 버튼이 꺼지면 초점은 useRefreshFocus가 제목으로 옮긴다
      setAllAcross(false);
      setSelected([]);
      setNotice(`클러스터 ${result.changed}개를 ${mode === "open" ? "공개" : "비공개"}로 바꿨어요.`);
      setConfirming(null);
      if (focusId !== undefined) armFocus(focusId);
      startRefresh(() => router.refresh());
    } catch (caught) {
      // 오류 문구는 표 위에 보이므로 확인 창을 닫아야 읽을 수 있다(예: 수집 중 409 FEED_COLLECT_RUNNING)
      setConfirming(null);
      setError(caught instanceof ApiError ? caught.message : "클러스터를 바꾸지 못했어요. 잠시 후 다시 시도해 주세요.");
      // 409(수집 중, 목록이 바뀜)면 본 범위가 맞지 않으니 전체 선택을 풀고 목록을 다시 받는다. 관리자가 바뀐 개수를 보고 다시 고르게 한다
      if (caught instanceof ApiError && caught.status === 409) {
        setAllAcross(false);
        setSelected([]);
        // 선택을 비우면 버튼이 꺼져 초점이 빠지므로, 성공했을 때처럼 다시 그린 뒤 제목으로 옮긴다
        if (focusId !== undefined) armFocus(focusId);
        startRefresh(() => router.refresh());
      }
    } finally {
      setSubmitting(null);
    }
  }

  if (clusters.content.length === 0) {
    return (
      <div>
        <AdminNotice>{notice}</AdminNotice>
        <div ref={emptyRef} tabIndex={-1}>
          {empty}
        </div>
      </div>
    );
  }

  const word = confirming === "close" ? "비공개" : "공개";

  return (
    <div>
      <AdminNotice>{notice}</AdminNotice>
      {error && (
        <p role="alert" className="field-error">
          {error}
        </p>
      )}
      {allAcross ? (
        <p className={styles.clusterSelect}>
          {label} 클러스터 {formatCount(clusters.totalElements)}개를 모두 골랐어요.
          <button type="button" className="btn btn-ghost btn-sm" onClick={() => {
            setAllAcross(false);
            setSelected([]);
          }}>
            선택 해제
          </button>
        </p>
      ) : (
        allPicked &&
        clusters.totalElements > ids.length && (
          <p className={styles.clusterSelect}>
            이 페이지 {formatCount(ids.length)}개를 골랐어요.
            <button type="button" className="btn btn-ghost btn-sm" onClick={() => setAllAcross(true)}>
              {label} 클러스터 {formatCount(clusters.totalElements)}개 모두 고르기
            </button>
          </p>
        )
      )}
      <div className={styles.clusterBar}>
        <h3 ref={titleRef} tabIndex={-1} className={styles.clusterCount}>
          {formatCount(selectionCount)}개 선택
        </h3>
        <button
          ref={openRef}
          type="button"
          className="btn btn-primary btn-sm"
          disabled={busy || selectionCount === 0 || tooMany || nothingToChange("open")}
          onClick={() => ask("open")}
        >
          {submitting === "open" ? "바꾸는 중..." : "공개로"}
        </button>
        <button
          ref={closeRef}
          type="button"
          className="btn btn-secondary btn-sm"
          disabled={busy || selectionCount === 0 || tooMany || nothingToChange("close")}
          onClick={() => ask("close")}
        >
          {submitting === "close" ? "바꾸는 중..." : "비공개로"}
        </button>
        {tooMany && <span className="field-hint">한 번에 {MAX_CLUSTER_SELECTION}개까지 바꿀 수 있어요.</span>}
      </div>
      <div className="table-wrap">
        <table className="table">
          <colgroup>
            <col className={styles.checkCol} />
            <col />
            <col />
            <col />
          </colgroup>
          <thead>
            <tr>
              <th scope="col">
                <input
                  type="checkbox"
                  aria-label="이 페이지 모두 선택"
                  checked={allPicked}
                  onChange={togglePage}
                />
              </th>
              <th scope="col">이름</th>
              <th scope="col">공개 피드 수</th>
              <th scope="col">상태</th>
            </tr>
          </thead>
          <tbody>
            {clusters.content.map((cluster) => (
              <tr key={cluster.id} className={picked.includes(cluster.id) || allAcross ? styles.checked : undefined}>
                <td>
                  <input
                    type="checkbox"
                    aria-label={`${cluster.name} 선택`}
                    checked={allAcross || picked.includes(cluster.id)}
                    onChange={() => toggle(cluster.id)}
                  />
                </td>
                <td className="truncate">{cluster.name}</td>
                <td>{formatCount(cluster.feedCount)}</td>
                <td>
                  <AdminStatus status={cluster.isPublic ? "공개" : "비공개"} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <Pagination currentPage={toUiPage(clusters.page)} totalPages={clusters.totalPages} pageKey="cpage" />
      <Modal
        open={confirming !== null}
        busy={submitting !== null}
        onClose={() => setConfirming(null)}
        // "전체" 필터에는 이미 그 상태인 클러스터도 들어 있어서, 실제로 바뀌는 것은 반대 상태인 것뿐임을 밝힌다
        title={
          filter.open === "all"
            ? `조건에 맞는 클러스터 ${formatCount(clusters.totalElements)}개 중 ${confirming === "close" ? "공개" : "비공개"}인 것을 모두 ${word}로 바꿀까요?`
            : `클러스터 ${formatCount(clusters.totalElements)}개를 ${word}로 바꿀까요?`
        }
        actions={
          <>
            <button
              type="button"
              className="btn btn-secondary"
              disabled={submitting !== null}
              onClick={() => setConfirming(null)}
            >
              취소
            </button>
            <button
              type="button"
              className="btn btn-primary"
              disabled={submitting !== null}
              onClick={() => void applyAll()}
            >
              {submitting !== null ? "바꾸는 중..." : `${word}로 바꾸기`}
            </button>
          </>
        }
      >
        {confirming === "close"
          ? "그 클러스터의 영상이 사용자 피드에서 빠집니다."
          : "그 클러스터의 영상이 사용자 피드에 바로 나옵니다."}
      </Modal>
    </div>
  );
}

function filterLabel(open: ClusterOpenFilter, query: string): string {
  const visibility = open === "public" ? "공개" : open === "private" ? "비공개" : "전체";
  if (!query) return visibility;
  const searched = `"${query}" 검색 결과`;
  return open === "all" ? searched : `${visibility} · ${searched}`;
}
