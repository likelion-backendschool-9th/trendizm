"use client";

import { useRouter } from "next/navigation";
import { useState, useTransition, type ReactNode } from "react";
import { AdminNotice, AdminStatus } from "@/app/admin/components/AdminParts";
import { formatCount } from "@/app/admin/_lib/format";
import { MAX_CLUSTER_SELECTION } from "@/app/admin/feeds/_lib/query";
import styles from "@/app/admin/feeds/_components/Feeds.module.css";
import type { AdminCluster } from "@/app/admin/feeds/_lib/types";
import Pagination from "@/components/Pagination";
import { apiFetch } from "@/lib/api/client";
import { ApiError, toUiPage, type PageResponse } from "@/lib/api/types";

// 클러스터 표. 고른 것을 한 번에 공개하거나 비공개로 바꾸고 목록을 다시 받는다.
export default function ClusterTable({
  clusters,
  empty,
}: {
  clusters: PageResponse<AdminCluster>;
  empty: ReactNode;
}) {
  const router = useRouter();
  const [refreshing, startRefresh] = useTransition();
  const [selected, setSelected] = useState<number[]>([]);
  const [submitting, setSubmitting] = useState<"open" | "close" | null>(null);
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");
  const ids = clusters.content.map((cluster) => cluster.id);
  const picked = selected.filter((id) => ids.includes(id));
  const allPicked = ids.length > 0 && picked.length === ids.length;
  const busy = submitting !== null || refreshing;
  const tooMany = picked.length > MAX_CLUSTER_SELECTION;

  function toggle(id: number) {
    setSelected((current) => (current.includes(id) ? current.filter((item) => item !== id) : [...current, id]));
  }

  function togglePage() {
    setSelected(allPicked ? [] : ids);
  }

  async function change(mode: "open" | "close") {
    if (picked.length === 0 || tooMany || busy) return;
    setSubmitting(mode);
    setError("");
    try {
      const changed = await apiFetch<AdminCluster[]>(`/api/admin/feeds/clusters/${mode}`, {
        method: "POST",
        body: { clusterIds: picked },
      });
      setSelected([]);
      setNotice(`클러스터 ${changed.length}개를 ${mode === "open" ? "공개" : "비공개"}로 바꿨어요.`);
      startRefresh(() => router.refresh());
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : "클러스터를 바꾸지 못했어요. 잠시 후 다시 시도해 주세요.");
    } finally {
      setSubmitting(null);
    }
  }

  if (clusters.content.length === 0) {
    return (
      <div>
        <AdminNotice>{notice}</AdminNotice>
        {empty}
      </div>
    );
  }

  return (
    <div>
      <AdminNotice>{notice}</AdminNotice>
      {error && (
        <p role="alert" className="field-error">
          {error}
        </p>
      )}
      <div className={styles.clusterBar}>
        <span>{picked.length}개 선택</span>
        <button
          type="button"
          className="btn btn-primary btn-sm"
          disabled={busy || picked.length === 0 || tooMany}
          onClick={() => void change("open")}
        >
          {submitting === "open" ? "바꾸는 중..." : "공개로"}
        </button>
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          disabled={busy || picked.length === 0 || tooMany}
          onClick={() => void change("close")}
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
              <tr key={cluster.id} className={picked.includes(cluster.id) ? styles.checked : undefined}>
                <td>
                  <input
                    type="checkbox"
                    aria-label={`${cluster.name} 선택`}
                    checked={picked.includes(cluster.id)}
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
    </div>
  );
}
