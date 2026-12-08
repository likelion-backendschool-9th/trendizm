"use client";

import { useEffect, useState } from "react";
import { AdminStats } from "@/app/admin/components/AdminParts";
import { formatCount } from "@/app/admin/_lib/format";
import { COLLECT_STATE_LABEL, formatInstant, platformLabel } from "@/app/admin/feeds/_lib/display";
import styles from "@/app/admin/feeds/_components/Feeds.module.css";
import type { FeedCollectProgress, ThumbnailCleanup, ThumbnailOrphans } from "@/app/admin/feeds/_lib/types";
import Modal from "@/components/Modal";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

const POLL_MS = 10_000;

const CONFIRM_TEXT =
  "약 2시간 걸리고 Gemini 비용이 약 $7 듭니다. 챗봇·AI 판단 보조와 Gemini 키를 함께 써서, 사용자가 적은 새벽에 시작하는 것을 권장합니다.";

/**
 * 진행 상황을 다시 받는다. 수집은 2시간쯤 걸려서 그사이 로그인이 풀릴 수 있다.
 * 401이면 로그인 화면으로 넘기지 않고(redirectOnUnauthorized: false) "signed-out"을 준다(#246 리뷰).
 * 그 밖의 실패는 null(다음 주기에 다시 받는다)
 */
async function loadStatus(): Promise<FeedCollectProgress | "signed-out" | null> {
  try {
    return await apiFetch<FeedCollectProgress>("/api/admin/feeds/status", { redirectOnUnauthorized: false });
  } catch (caught) {
    return caught instanceof ApiError && caught.status === 401 ? "signed-out" : null;
  }
}

// 수집 시작·진행과 썸네일 정리. 수집은 확인 팝업에서만 시작하고, 진행 중이면 10초마다 상태를 다시 받는다.
export default function CollectPanel({ initial }: { initial: FeedCollectProgress }) {
  const [progress, setProgress] = useState(initial);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [starting, setStarting] = useState(false);
  const [guide, setGuide] = useState("");
  const [orphans, setOrphans] = useState<ThumbnailOrphans | null>(null);
  const [cleanup, setCleanup] = useState<ThumbnailCleanup | null>(null);
  const [finding, setFinding] = useState(false);
  const [deleteOpen, setDeleteOpen] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [thumbGuide, setThumbGuide] = useState("");
  /** 상태를 다시 받다가 로그인이 풀렸으면 true. 다시 받기를 멈추고 안내만 둔다 */
  const [signedOut, setSignedOut] = useState(false);


  useEffect(() => {
    if (progress.state !== "RUNNING" || signedOut) return;
    let ignore = false;
    const timer = window.setInterval(() => {
      // 다른 탭을 보고 있으면 이번 주기는 건너뛴다. 돌아오면 다음 주기에 받는다
      if (document.hidden) return;
      void loadStatus().then((result) => {
        if (ignore) return;
        if (result === "signed-out") setSignedOut(true);
        else if (result) setProgress(result);
      });
    }, POLL_MS);
    return () => {
      ignore = true;
      window.clearInterval(timer);
    };
  }, [progress.state, signedOut]);

  async function start() {
    setStarting(true);
    setGuide("");
    try {
      const next = await apiFetch<FeedCollectProgress>("/api/admin/feeds", { method: "POST" });
      setProgress(next);
      setConfirmOpen(false);
    } catch (caught) {
      setGuide(caught instanceof ApiError ? caught.message : "수집을 시작하지 못했어요. 잠시 후 다시 시도해 주세요.");
      setConfirmOpen(false);
      // 다른 관리자나 다른 탭이 먼저 시작했다. 지금 상태를 받아 진행 화면·다시 받기·"수집 중" 버튼을 켠다(#246 리뷰)
      if (caught instanceof ApiError && caught.status === 409) {
        const result = await loadStatus();
        if (result === "signed-out") setSignedOut(true);
        else if (result) setProgress(result);
      }
    } finally {
      setStarting(false);
    }
  }

  async function findOrphans() {
    setFinding(true);
    setThumbGuide("");
    setCleanup(null);
    try {
      setOrphans(await apiFetch<ThumbnailOrphans>("/api/admin/feeds/thumbnails/cleanup"));
    } catch (caught) {
      setThumbGuide(
        caught instanceof ApiError ? caught.message : "파일을 찾지 못했어요. 잠시 후 다시 시도해 주세요.",
      );
    } finally {
      setFinding(false);
    }
  }

  async function removeOrphans() {
    setDeleting(true);
    setThumbGuide("");
    try {
      const result = await apiFetch<ThumbnailCleanup>("/api/admin/feeds/thumbnails/cleanup", { method: "POST" });
      setCleanup(result);
      setOrphans(null);
      setDeleteOpen(false);
    } catch (caught) {
      setThumbGuide(
        caught instanceof ApiError ? caught.message : "파일을 지우지 못했어요. 잠시 후 다시 시도해 주세요.",
      );
      setDeleteOpen(false);
    } finally {
      setDeleting(false);
    }
  }

  const stateLabel = COLLECT_STATE_LABEL[progress.state] ?? progress.state;
  const running = progress.state === "RUNNING";

  return (
    <div>
      <section className={styles.block}>
        <h3 className={styles.blockTitle}>수집</h3>
        <p className={styles.blockLead}>진행 중이면 10초마다 상태를 다시 받고, 끝나면 멈춥니다.</p>
        {/* 진행 중이면 서버가 409로 거절하므로 누르지 못하게 둔다 */}
        <button
          type="button"
          className="btn btn-primary"
          disabled={starting || running}
          onClick={() => setConfirmOpen(true)}
        >
          {running ? "수집 중" : "수집 시작"}
        </button>
        {guide && (
          <p role="status" className={styles.guide}>
            {guide}
          </p>
        )}
        {signedOut && (
          <p role="status" className={styles.guide}>
            로그인이 풀려 진행 상황을 받지 못했어요. 다시 로그인한 뒤 이 화면을 새로 고쳐 주세요.
          </p>
        )}
        <dl className={styles.times}>
          <div>
            <dt>상태</dt>
            <dd>{stateLabel}</dd>
          </div>
          <div>
            <dt>시작</dt>
            <dd>{formatInstant(progress.startedAt)}</dd>
          </div>
          <div>
            <dt>끝</dt>
            <dd>{formatInstant(progress.finishedAt)}</dd>
          </div>
        </dl>
        {progress.message && <p className={styles.message}>{progress.message}</p>}
        {progress.state !== "IDLE" && (
          <AdminStats
            stats={[
              { label: "순위 링크", value: formatCount(progress.linkCount) },
              { label: "대상", value: formatCount(progress.targetCount) },
              { label: "분석", value: formatCount(progress.analyzedCount) },
              { label: "저장", value: formatCount(progress.createdCount) },
              { label: "건너뜀", value: formatCount(progress.skippedCount) },
              { label: "실패", value: formatCount(progress.failedCount) },
              { label: "새 클러스터", value: formatCount(progress.clusterCreatedCount) },
            ]}
          />
        )}
        {progress.failed.length > 0 && (
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th scope="col">줄</th>
                  <th scope="col">플랫폼</th>
                  <th scope="col">영상 ID</th>
                  <th scope="col">이유</th>
                </tr>
              </thead>
              <tbody>
                {progress.failed.map((row) => (
                  <tr key={`${row.line}-${row.platform}-${row.externalId}`}>
                    <td>{row.line}</td>
                    <td>{platformLabel(row.platform)}</td>
                    <td className="truncate">{row.externalId}</td>
                    <td>{row.reason}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {progress.failedCount > progress.failed.length && (
          <p className="field-hint">실패한 줄은 최대 100개만 보여요. 전체 {formatCount(progress.failedCount)}건이에요.</p>
        )}
      </section>

      <section className={styles.block}>
        <h3 className={styles.blockTitle}>썸네일 정리</h3>
        <p className={styles.blockLead}>피드에 연결되지 않은 썸네일 파일을 찾아 지웁니다. 지운 파일은 되돌릴 수 없어요.</p>
        <button type="button" className="btn btn-secondary" disabled={finding || deleting} onClick={() => void findOrphans()}>
          {finding ? "찾는 중..." : "쓰지 않는 파일 찾기"}
        </button>
        {thumbGuide && (
          <p role="status" className={styles.guide}>
            {thumbGuide}
          </p>
        )}
        {orphans && (
          <>
            <p>
              쓰지 않는 파일 {formatCount(orphans.orphanCount)}개 (폴더 전체 {formatCount(orphans.fileCount)}개)
            </p>
            {orphans.files.length > 0 && (
              <ul className={styles.files}>
                {orphans.files.map((file) => (
                  <li key={file}>{file}</li>
                ))}
              </ul>
            )}
            <button
              type="button"
              className="btn btn-primary"
              disabled={deleting || orphans.orphanCount === 0}
              onClick={() => setDeleteOpen(true)}
            >
              지우기
            </button>
          </>
        )}
        {cleanup && (
          <>
            <p role="status">{formatCount(cleanup.deletedCount)}개를 지웠어요.</p>
            {cleanup.failed.length > 0 && (
              <>
                <p>지우지 못한 파일 {formatCount(cleanup.failed.length)}개</p>
                <ul className={styles.files}>
                  {cleanup.failed.map((file) => (
                    <li key={file}>{file}</li>
                  ))}
                </ul>
              </>
            )}
          </>
        )}
      </section>

      <Modal
        open={confirmOpen}
        busy={starting}
        onClose={() => setConfirmOpen(false)}
        title="수집을 시작할까요?"
        actions={
          <>
            <button type="button" className="btn btn-secondary" disabled={starting} onClick={() => setConfirmOpen(false)}>
              취소
            </button>
            <button type="button" className="btn btn-primary" disabled={starting} onClick={() => void start()}>
              {starting ? "시작하는 중..." : "수집 시작"}
            </button>
          </>
        }
      >
        <p>{CONFIRM_TEXT}</p>
      </Modal>

      <Modal
        open={deleteOpen}
        busy={deleting}
        onClose={() => setDeleteOpen(false)}
        title="쓰지 않는 썸네일을 지울까요?"
        actions={
          <>
            <button type="button" className="btn btn-secondary" disabled={deleting} onClick={() => setDeleteOpen(false)}>
              취소
            </button>
            <button type="button" className="btn btn-primary" disabled={deleting} onClick={() => void removeOrphans()}>
              {deleting ? "지우는 중..." : "지우기"}
            </button>
          </>
        }
      >
        <p>
          쓰지 않는 파일 {formatCount(orphans?.orphanCount ?? 0)}개를 지워요. 지운 파일은 되돌릴 수 없어요.
        </p>
      </Modal>
    </div>
  );
}
