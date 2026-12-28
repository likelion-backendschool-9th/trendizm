import type { FeedCollectStage, FeedCollectState } from "@/app/admin/feeds/_lib/types";

export const PLATFORM_LABEL: Record<string, string> = {
  youtube: "YouTube",
  instagram: "Instagram",
  tiktok: "TikTok",
  x: "X",
};

export const FORMAT_LABEL: Record<string, string> = {
  long: "롱폼",
  short: "숏폼",
};

export const COLLECT_STATE_LABEL: Record<FeedCollectState, string> = {
  IDLE: "실행 전",
  RUNNING: "진행 중",
  COMPLETED: "완료",
  STOPPED: "중단",
  FAILED: "오류",
};

export const COLLECT_STAGE_LABEL: Record<FeedCollectStage, string> = {
  SELECT: "대상 고르기",
  METADATA: "영상 정보 모으기",
  ANALYZE: "Gemini 분석",
  SAVE: "피드에 저장",
};

export function platformLabel(platform: string): string {
  return PLATFORM_LABEL[platform] ?? platform;
}

export function formatLabel(format: string): string {
  return FORMAT_LABEL[format] ?? format;
}

/** 재생 길이(초)를 분:초 또는 시:분:초로. 모르면 "-" */
export function formatDuration(seconds: number | null): string {
  if (seconds == null) return "-";
  const total = Math.max(0, seconds);
  const hours = Math.floor(total / 3600);
  const minutes = Math.floor((total % 3600) / 60);
  const remain = total % 60;
  const pad = (value: number) => String(value).padStart(2, "0");
  return hours > 0 ? `${hours}:${pad(minutes)}:${pad(remain)}` : `${pad(minutes)}:${pad(remain)}`;
}

/** 걸린 시간(초)을 "2시간 17분 05초", "46분 09초", "9초"로 */
export function formatSpan(seconds: number): string {
  const total = Math.floor(seconds);
  if (total < 1) return "1초 미만";
  const hours = Math.floor(total / 3600);
  const minutes = Math.floor((total % 3600) / 60);
  const remain = total % 60;
  if (hours === 0 && minutes === 0) return `${remain}초`;
  return `${hours > 0 ? `${hours}시간 ` : ""}${minutes}분 ${String(remain).padStart(2, "0")}초`;
}

/** 시각을 이 브라우저의 지역 시각 "22:44:03"으로 */
export function formatClock(value: string | number): string {
  const date = new Date(value);
  return [date.getHours(), date.getMinutes(), date.getSeconds()].map((part) => String(part).padStart(2, "0")).join(":");
}

/** 수집 시각(Instant)을 이 브라우저의 지역 시각으로. 없으면 "-" */
export function formatInstant(value: string | null): string {
  if (!value) return "-";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  const pad = (part: number) => String(part).padStart(2, "0");
  return `${date.getFullYear()}.${pad(date.getMonth() + 1)}.${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

/** http와 https만 링크로 연다. 다른 스킴은 글자로만 보여 누를 수 없게 한다 */
export function httpUrl(url: string | null | undefined): string | null {
  if (!url) return null;
  try {
    const parsed = new URL(url);
    return parsed.protocol === "http:" || parsed.protocol === "https:" ? url : null;
  } catch {
    return null;
  }
}
