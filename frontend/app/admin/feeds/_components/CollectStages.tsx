"use client";

import Link from "next/link";
import { useEffect, useMemo, useState, type ReactNode } from "react";
import CollectLog from "@/app/admin/feeds/_components/CollectLog";
import styles from "@/app/admin/feeds/_components/Collect.module.css";
import { formatCount } from "@/app/admin/_lib/format";
import { COLLECT_STAGE_LABEL, formatSpan, platformLabel } from "@/app/admin/feeds/_lib/display";
import { feedScreenHref, parseFeedScreenQuery } from "@/app/admin/feeds/_lib/query";
import type {
  FeedCollectLogLine,
  FeedCollectProgress,
  FeedCollectStage,
  FeedCollectStageTime,
} from "@/app/admin/feeds/_lib/types";
import Icon from "@/components/Icon";

const STAGES: FeedCollectStage[] = ["SELECT", "METADATA", "ANALYZE", "SAVE"];

/** wait: 아직 시작 전, now: 진행 중, done: 끝남, stopped: 이 단계에서 수집이 멈춤(오류·중단) */
type StageStatus = "wait" | "now" | "done" | "stopped";

const STATUS_LABEL: Record<StageStatus, string> = { wait: "대기", now: "진행 중", done: "끝남", stopped: "멈춤" };

const CLUSTERS_HREF = feedScreenHref(parseFeedScreenQuery({}), { tab: "clusters" });

// 수집 한 번의 단계별 진행과 로그. 수집이 바뀌면 부모가 key를 바꿔 새로 그린다(펼친 로그가 다음 수집까지 남지 않게).
export default function CollectStages({ progress, log }: { progress: FeedCollectProgress; log: FeedCollectLogLine[] }) {
  /** 직접 펴거나 접은 단계. 없으면 진행 중이거나 멈춘 단계만 편다 */
  const [toggled, setToggled] = useState<Partial<Record<FeedCollectStage, boolean>>>({});
  const linesByStage = useMemo(() => {
    const grouped: Record<FeedCollectStage, FeedCollectLogLine[]> = { SELECT: [], METADATA: [], ANALYZE: [], SAVE: [] };
    for (const line of log) grouped[line.stage].push(line);
    return grouped;
  }, [log]);

  const running = progress.state === "RUNNING";
  const started = progress.stages.map((time) => time.stage);
  // 진행 중이면 시작한 단계와 그 뒤에 남은 단계를 보인다. 서버의 feed_pipeline.py가 예전 파일이면 분석 단계를 건너뛰고 저장으로 간다.
  // 끝났으면 시작한 단계만 보인다. 새 영상이 없으면 대상 고르기에서 끝난다
  const lastStarted = STAGES.findLastIndex((stage) => started.includes(stage));
  const stages = running ? STAGES.filter((stage, index) => started.includes(stage) || index > lastStarted) : started;

  return (
    <ol className={styles.stages}>
      {stages.map((stage, index) => {
        const time = progress.stages.find((item) => item.stage === stage);
        const status = stageStatus(progress, time);
        const lines = linesByStage[stage];
        const open = toggled[stage] ?? (status === "now" || status === "stopped");
        const label = COLLECT_STAGE_LABEL[stage];
        return (
          <li key={stage} className={styles.stage} data-status={status}>
            <span role="img" aria-label={STATUS_LABEL[status]} className={styles.mark}>
              {status === "done" ? (
                <Icon name="check" size={16} strokeWidth={2.25} />
              ) : status === "stopped" ? (
                <Icon name="alert" size={16} strokeWidth={2} />
              ) : (
                index + 1
              )}
            </span>
            <div className={styles.stageBody}>
              <div className={styles.stageHead}>
                <h4 className={styles.stageName}>{label}</h4>
                <span className={styles.stageTime}>
                  {time ? <Elapsed from={time.startedAt} to={time.finishedAt} /> : STATUS_LABEL.wait}
                </span>
              </div>
              <StageDetail stage={stage} status={status} progress={progress} />
              {lines.length > 0 && status !== "now" && (
                <button
                  type="button"
                  aria-expanded={open}
                  className={styles.logToggle}
                  onClick={() => setToggled((prev) => ({ ...prev, [stage]: !open }))}
                >
                  {open ? "로그 접기" : "로그 보기"}
                </button>
              )}
              {lines.length > 0 && open && <CollectLog lines={lines} label={`${label} 로그`} />}
            </div>
          </li>
        );
      })}
    </ol>
  );
}

function stageStatus(progress: FeedCollectProgress, time: FeedCollectStageTime | undefined): StageStatus {
  if (!time) return "wait";
  if (!time.finishedAt) return "now";
  const last = progress.stages.at(-1)?.stage === time.stage;
  return last && (progress.state === "FAILED" || progress.state === "STOPPED") ? "stopped" : "done";
}

/** 시작부터 끝까지 걸린 시간. 끝나지 않았으면 1초마다 다시 센다 */
export function Elapsed({ from, to }: { from: string; to: string | null }) {
  const [now, setNow] = useState(() => Date.now());

  useEffect(() => {
    if (to) return;
    const timer = window.setInterval(() => setNow(Date.now()), 1000);
    return () => window.clearInterval(timer);
  }, [to]);

  return <>{formatSpan(((to ? Date.parse(to) : now) - Date.parse(from)) / 1000)}</>;
}

function StageDetail({ stage, status, progress }: { stage: FeedCollectStage; status: StageStatus; progress: FeedCollectProgress }) {
  switch (stage) {
    case "SELECT":
      return <SelectDetail status={status} progress={progress} />;
    case "METADATA":
      return <MetadataDetail status={status} progress={progress} />;
    case "ANALYZE":
      return <AnalyzeDetail status={status} progress={progress} />;
    case "SAVE":
      return <SaveDetail status={status} progress={progress} />;
  }
}

type DetailProps = { status: StageStatus; progress: FeedCollectProgress };

const count = (value: number) => `${formatCount(value)}건`;

function platformCounts(progress: FeedCollectProgress): string {
  return progress.targetPlatforms.map(({ platform, count: value }) => `${platformLabel(platform)} ${count(value)}`).join(", ");
}

function SelectDetail({ status, progress }: DetailProps) {
  if (status === "now") return <Text>순위 링크에서 아직 피드에 없는 영상을 고르고 있어요.</Text>;
  if (status === "stopped") return <Text>영상을 고르다가 멈췄어요.</Text>;
  if (progress.targetCount === 0) {
    return <Text>순위 링크 {formatCount(progress.linkCount)}개를 확인했고, 새로 수집할 영상이 없어요.</Text>;
  }
  return (
    <Text>
      순위 링크 {formatCount(progress.linkCount)}개에서 영상 {count(progress.targetCount)}을 골랐어요. {platformCounts(progress)}
    </Text>
  );
}

function MetadataDetail({ status, progress }: DetailProps) {
  if (status === "wait") return <Text>고른 영상의 정보를 플랫폼에서 받아요.</Text>;
  if (status === "now") {
    return (
      <>
        <Text>{platformCounts(progress)}의 정보를 받고 있어요. 이 단계의 건수는 끝날 때 한꺼번에 나와요.</Text>
        {/* 얼마나 남았는지 알 수 없어 값 없이 움직이는 막대를 둔다 */}
        <div role="progressbar" aria-label="영상 정보 모으기" className={`skeleton ${styles.bar}`} />
      </>
    );
  }
  if (status === "stopped") return <Text>영상 정보를 받다가 멈췄어요.</Text>;
  // 받은 수(readyCount)는 분석 단계로 넘어갈 때 온다. 예전 feed_pipeline.py는 알려 주지 않아 0으로 남으므로 건수를 쓰지 않는다
  if (!progress.stages.some((time) => time.stage === "ANALYZE")) return <Text>영상 정보를 받았어요.</Text>;
  const excluded = progress.targetCount - progress.readyCount;
  return (
    <Text>
      {excluded > 0
        ? `${count(progress.readyCount)}을 받고 ${count(excluded)}은 뺐어요.`
        : `${count(progress.readyCount)}을 모두 받았어요.`}
    </Text>
  );
}

function AnalyzeDetail({ status, progress }: DetailProps) {
  if (status === "wait") return <Text>정보를 받은 영상만 분석해요.</Text>;
  const excluded = progress.targetCount - progress.readyCount;
  if (status === "now") {
    return <Progress label="Gemini 분석" value={progress.analyzedCount - excluded} total={progress.readyCount} />;
  }
  if (status === "stopped") {
    return (
      <Text>
        {count(progress.readyCount)} 중 {count(Math.max(progress.analyzedCount - excluded, 0))}까지 분석하고 멈췄어요.
      </Text>
    );
  }
  const failed = Math.max(progress.pipelineErrorCount - excluded, 0);
  return (
    <Text>
      {count(progress.readyCount - failed)}을 분석했{failed > 0 ? `고 ${count(failed)}은 실패했어요.` : "어요."}
    </Text>
  );
}

function SaveDetail({ status, progress }: DetailProps) {
  if (status === "wait") return <Text>분석이 모두 끝나면 한 건씩 저장해요.</Text>;
  if (status === "now") {
    const done = progress.createdCount + progress.skippedCount + progress.failedCount;
    return <Progress label="피드에 저장" value={done} total={progress.rowCount} />;
  }
  return (
    <>
      <Text>
        피드 {count(progress.createdCount)}을 저장{status === "stopped" ? "하고 멈췄어요." : "했어요."}
        {progress.clusterCreatedCount > 0 &&
          ` 새 클러스터 ${formatCount(progress.clusterCreatedCount)}개는 비공개로 만들었어요.`}
        {progress.skippedCount > 0 && ` 이미 있는 ${count(progress.skippedCount)}은 건너뛰었어요.`}
      </Text>
      {progress.clusterCreatedCount > 0 && (
        <Link href={CLUSTERS_HREF} className={`btn btn-secondary ${styles.stageAction}`}>
          클러스터 공개하러 가기
        </Link>
      )}
    </>
  );
}

function Text({ children }: { children: ReactNode }) {
  return <p className={styles.stageText}>{children}</p>;
}

function Progress({ label, value, total }: { label: string; value: number; total: number }) {
  const done = Math.min(Math.max(value, 0), total);
  const percent = total > 0 ? ((done / total) * 100).toFixed(1) : "0";
  return (
    <>
      <p className={styles.stageText}>
        <b className={styles.current}>{formatCount(done)}</b> / {count(total)} ({percent}%)
      </p>
      <div
        role="progressbar"
        aria-label={label}
        aria-valuemin={0}
        aria-valuemax={total}
        aria-valuenow={done}
        className={`meter ${styles.bar}`}
      >
        <span className="meter-fill" style={{ width: `${percent}%` }} />
      </div>
    </>
  );
}
