"use client";

import { useState } from "react";
import CollectErrors from "@/app/admin/feeds/_components/CollectErrors";
import CollectStages, { Elapsed } from "@/app/admin/feeds/_components/CollectStages";
import collectStyles from "@/app/admin/feeds/_components/Collect.module.css";
import { formatCount } from "@/app/admin/_lib/format";
import { COLLECT_STATE_LABEL, formatClock, formatInstant } from "@/app/admin/feeds/_lib/display";
import styles from "@/app/admin/feeds/_components/Feeds.module.css";
import type { FeedCollectProgress, ThumbnailCleanup, ThumbnailOrphans } from "@/app/admin/feeds/_lib/types";
import { useCollectStream, type CollectStream } from "@/app/admin/feeds/_lib/useCollectStream";
import Modal from "@/components/Modal";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

const CONFIRM_TEXT =
  "약 2시간 걸리고 Gemini 비용이 약 $7 듭니다. 챗봇·AI 판단 보조와 Gemini 키를 함께 써서, 사용자가 적은 새벽에 시작하는 것을 권장합니다.";

// 수집 시작·진행과 썸네일 정리. 수집은 확인 팝업에서만 시작하고, 상태와 로그는 SSE로 받는다(useCollectStream).
export default function CollectPanel() {
  const { begin, ...stream } = useCollectStream();
  const { progress, connection, reconnect } = stream;
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [starting, setStarting] = useState(false);
  const [guide, setGuide] = useState("");
  const [orphans, setOrphans] = useState<ThumbnailOrphans | null>(null);
  const [cleanup, setCleanup] = useState<ThumbnailCleanup | null>(null);
  const [finding, setFinding] = useState(false);
  const [deleteOpen, setDeleteOpen] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [thumbGuide, setThumbGuide] = useState("");

  async function start() {
    setStarting(true);
    setGuide("");
    try {
      begin(await apiFetch<FeedCollectProgress>("/api/admin/feeds", { method: "POST" }));
      setConfirmOpen(false);
    } catch (caught) {
      setGuide(caught instanceof ApiError ? caught.message : "수집을 시작하지 못했어요. 잠시 후 다시 시도해 주세요.");
      setConfirmOpen(false);
      // 다른 관리자나 다른 탭이 먼저 시작했다. 새로 연결해 그 수집의 진행과 "수집 중" 버튼을 보인다(#246 리뷰)
      if (caught instanceof ApiError && caught.status === 409) reconnect();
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

  const running = progress?.state === "RUNNING";

  return (
    <div>
      <section className={styles.block}>
        <h3 className={styles.blockTitle}>수집</h3>
        <p className={styles.blockLead}>{leadText(progress)}</p>
        <div className={collectStyles.control}>
          {/* 진행 중이면 서버가 409로 거절하므로 누르지 못하게 둔다. 상태를 받기 전에는 진행 중인지 알 수 없다 */}
          <button
            type="button"
            className="btn btn-primary"
            disabled={starting || running || !progress}
            onClick={() => setConfirmOpen(true)}
          >
            {running ? "수집 중" : "수집 시작"}
          </button>
          <CollectSummary stream={stream} />
        </div>
        {guide && (
          <p role="status" className={`notice ${collectStyles.notice}`}>
            {guide}
          </p>
        )}
        <ConnectionNotice connection={connection} error={stream.error} onReconnect={reconnect} />
        {stream.interrupted && (
          <p role="status" className={`notice ${collectStyles.notice}`}>
            서버가 다시 시작되어 진행 중이던 수집이 중단됐어요. 다시 시작하면 이미 분석한 영상은 다시 분석하지 않아요.
          </p>
        )}
        {(progress?.state === "FAILED" || progress?.state === "STOPPED") && progress.message && (
          <p role="alert" className={`notice notice-danger ${collectStyles.notice}`}>
            {progress.message}
          </p>
        )}
        {progress && progress.state !== "IDLE" && (
          <>
            <CollectStages key={progress.startedAt} progress={progress} log={stream.log} />
            <CollectErrors progress={progress} />
          </>
        )}
      </section>

      <section className={styles.block}>
        <h3 className={styles.blockTitle}>썸네일 정리</h3>
        <p className={styles.blockLead}>피드에 연결되지 않은 썸네일 파일을 찾아 지웁니다. 지운 파일은 되돌릴 수 없어요. 수집 중에는 쓸 수 없어요.</p>
        <button type="button" className="btn btn-secondary" disabled={finding || deleting || running} onClick={() => void findOrphans()}>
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
              disabled={deleting || running || orphans.orphanCount === 0}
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

function leadText(progress: FeedCollectProgress | null): string {
  if (!progress) return "진행 상황을 불러오는 중이에요.";
  if (progress.state === "RUNNING") {
    return "단계마다 진행과 로그를 실시간으로 보여 줍니다. 이 화면을 닫아도 수집은 계속돼요.";
  }
  if (progress.state === "IDLE") {
    return "순위 링크 중 아직 피드에 없는 영상을 모아 저장합니다. 시작하면 단계별 진행과 로그가 여기에 나와요.";
  }
  return "마지막 수집의 결과입니다. 서버를 다시 켜면 지워져요.";
}

// 버튼 옆 한 줄. 진행 중이면 연결 상태를, 끝났으면 결과를 보인다.
function CollectSummary({ stream: { progress, connection, receivedAt } }: { stream: CollectStream }) {
  if (!progress) {
    if (connection !== "retrying") return null;
    return (
      <p role="status" className={collectStyles.summary}>
        <span className={collectStyles.state}>서버에 연결하지 못해 다시 시도하는 중</span>
      </p>
    );
  }
  if (!progress.startedAt) return null;

  const running = progress.state === "RUNNING";
  let label = COLLECT_STATE_LABEL[progress.state];
  let tone = progress.state === "COMPLETED" ? "good" : progress.state === "FAILED" ? "bad" : undefined;
  if (running) {
    tone = connection === "live" ? "good" : undefined;
    label =
      connection === "live"
        ? "실시간 연결됨"
        : connection === "connecting"
          ? "연결하는 중"
          : connection === "retrying"
            ? `연결이 끊겨 다시 연결하는 중${receivedAt ? ` (마지막 수신 ${formatClock(receivedAt)})` : ""}`
            : "실시간 연결 안 됨";
  }

  return (
    <div className={collectStyles.summary}>
      <span role="status" className={collectStyles.state} data-tone={tone}>
        {label}
      </span>
      <span>시작 {formatInstant(progress.startedAt)}</span>
      <span>
        {running ? "경과" : "걸린 시간"} <Elapsed key={progress.startedAt} from={progress.startedAt} to={progress.finishedAt} />
      </span>
    </div>
  );
}

// 다시 연결하지 않고 멈춘 이유
function ConnectionNotice({
  connection,
  error,
  onReconnect,
}: Pick<CollectStream, "connection" | "error"> & { onReconnect: () => void }) {
  if (connection === "signed-out") {
    return (
      <p role="status" className={`notice ${collectStyles.notice}`}>
        로그인이 풀려 진행 상황을 받지 못했어요. 다시 로그인한 뒤 이 화면을 새로 고쳐 주세요.
      </p>
    );
  }
  if (connection !== "evicted" && connection !== "failed") return null;
  return (
    <div role="status" className={`notice ${collectStyles.notice}`}>
      <p>
        {connection === "evicted"
          ? "이 화면을 연 곳이 많아 실시간 연결을 닫았어요. 수집은 계속되고 있어요."
          : `진행 상황을 받지 못했어요. ${error ?? ""}`}
      </p>
      <button type="button" className="btn btn-sm btn-secondary" onClick={onReconnect}>
        다시 연결
      </button>
    </div>
  );
}
