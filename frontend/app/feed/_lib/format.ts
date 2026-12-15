// 피드 응답을 화면에 보일 글자로 바꾼다. 서버(첫 목록)와 브라우저('더보기'로 받은 목록)가 함께 쓰므로 순수 함수만 둔다.

import type { Feed, FeedPlatformInfo, FeedVideo, PlatformLabels } from "@/app/feed/_lib/types";

/** 썸네일이 없거나 불러오지 못했을 때 보이는 그림 */
export const NO_THUMBNAIL = "/assets/notfound.jpg";

/** 관리자가 아직 피드를 열지 않았을 때(공개 클러스터가 없음) 피드 목록이 주는 오류 코드(503)와 그때 보이는 안내 */
export const FEED_NOT_OPEN = "FEED_NOT_OPEN";
export const FEED_CLOSED_MESSAGE = "현재 점검중입니다. 잠시 후에 다시 시도해주세요.";

/** 게시 시각(publishedAt)의 시간대. 피드 수집 파이프라인이 한국 시각으로 저장하고 응답에는 시간대 표시가 없다 */
const PUBLISHED_AT_OFFSET = "+09:00";

export function toPlatformLabels(platforms: FeedPlatformInfo[]): PlatformLabels {
  return Object.fromEntries(platforms.map((platform) => [platform.slug, platform.label]));
}

/** now는 상대 시각("2일 전")의 기준(밀리초). 서버와 브라우저가 각자 현재 시각을 넘긴다 */
export function toFeedVideo(feed: Feed, labels: PlatformLabels, now: number): FeedVideo {
  return {
    id: feed.id,
    title: feed.title,
    platformSlug: feed.platform,
    // 플랫폼 목록을 불러오지 못했으면 slug를 그대로 보인다
    platform: labels[feed.platform] ?? feed.platform,
    duration: feed.durationSeconds == null ? null : formatDuration(feed.durationSeconds),
    channel: feed.profileName,
    views: feed.viewCount == null ? null : `조회 ${formatCount(feed.viewCount)}`,
    publishedAgo: feed.publishedAt == null ? null : formatTimeAgo(feed.publishedAt, now),
    thumbnailUrl: feed.thumbnailUrl,
    // 수집한 주소라 javascript: 같은 주소가 링크로 들어가지 않게 http·https만 쓴다
    sourceUrl: /^https?:\/\//i.test(feed.sourceUrl) ? feed.sourceUrl : null,
  };
}

/** 1시간이 안 되면 08:24, 넘으면 1:02:03 */
export function formatDuration(totalSeconds: number): string {
  const seconds = Math.max(0, Math.floor(totalSeconds));
  const hours = Math.floor(seconds / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  const rest = String(seconds % 60).padStart(2, "0");
  return hours > 0 ? `${hours}:${String(minutes).padStart(2, "0")}:${rest}` : `${String(minutes).padStart(2, "0")}:${rest}`;
}

/** 950, 9.5천, 12.4만, 1.2억. 소수 첫째 자리까지 버림하고 .0은 뺀다 */
export function formatCount(count: number): string {
  // 단위와, 소수 첫째 자리까지 남기려고 나누는 수(단위의 1/10)
  const units: [string, number, number][] = [
    ["억", 100_000_000, 10_000_000],
    ["만", 10_000, 1_000],
    ["천", 1_000, 100],
  ];
  for (const [unit, size, tenth] of units) {
    if (count >= size) {
      return `${Math.floor(count / tenth) / 10}${unit}`;
    }
  }
  return String(Math.max(0, count));
}

/** 방금 전, 5분 전, 3시간 전, 2일 전, 1주 전, 3개월 전, 1년 전 */
export function formatTimeAgo(publishedAt: string, now: number): string {
  const time = Date.parse(publishedAt + PUBLISHED_AT_OFFSET);
  if (Number.isNaN(time)) {
    return "";
  }
  const minutes = Math.floor((now - time) / 60_000);
  if (minutes < 1) {
    return "방금 전";
  }
  if (minutes < 60) {
    return `${minutes}분 전`;
  }
  const hours = Math.floor(minutes / 60);
  if (hours < 24) {
    return `${hours}시간 전`;
  }
  const days = Math.floor(hours / 24);
  if (days < 7) {
    return `${days}일 전`;
  }
  if (days < 30) {
    return `${Math.floor(days / 7)}주 전`;
  }
  if (days < 365) {
    return `${Math.floor(days / 30)}개월 전`;
  }
  return `${Math.floor(days / 365)}년 전`;
}
