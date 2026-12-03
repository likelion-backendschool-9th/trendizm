import type { ChatConversation } from "@/app/chat/_lib/chatApi";

const DAY_MS = 24 * 60 * 60 * 1000;
const KST_OFFSET_MS = 9 * 60 * 60 * 1000;

/** 지금 시각을 백엔드 시각과 같은 모양(한국 시간)으로. 예: 2026-12-03T10:15:30 */
export function nowInKorea(): string {
  return new Date(Date.now() + KST_OFFSET_MS).toISOString().slice(0, 19);
}

/** 한국 시간으로 다음 자정까지 남은 시간(ms) */
export function msUntilKoreanMidnight(): number {
  return DAY_MS - ((Date.now() + KST_OFFSET_MS) % DAY_MS);
}

/** 대화 목록을 오늘 / 지난 7일 / 이전으로 나눈다. 받은 순서(최신순)는 그대로이고 빈 묶음은 뺀다 */
export function groupByDate(conversations: ChatConversation[]): { label: string; items: ChatConversation[] }[] {
  const today = Date.parse(nowInKorea().slice(0, 10));
  const daysAgo = (conversation: ChatConversation) =>
    (today - Date.parse(conversation.lastMessageAt.slice(0, 10))) / DAY_MS;
  return [
    { label: "오늘", items: conversations.filter((item) => daysAgo(item) <= 0) },
    { label: "지난 7일", items: conversations.filter((item) => daysAgo(item) > 0 && daysAgo(item) <= 7) },
    { label: "이전", items: conversations.filter((item) => daysAgo(item) > 7) },
  ].filter((group) => group.items.length > 0);
}

/** 사이트 주소 → 플랫폼 색 점(.b-plat의 data-platform)과 이름. 하위 도메인(m.youtube.com)도 같은 플랫폼이다 */
const PLATFORMS: { host: string; slug: string; label: string }[] = [
  { host: "youtube.com", slug: "youtube", label: "YouTube" },
  { host: "youtu.be", slug: "youtube", label: "YouTube" },
  { host: "instagram.com", slug: "instagram", label: "Instagram" },
  { host: "tiktok.com", slug: "tiktok", label: "TikTok" },
  { host: "threads.net", slug: "threads", label: "Threads" },
  { host: "threads.com", slug: "threads", label: "Threads" },
  { host: "x.com", slug: "x", label: "X" },
  { host: "twitter.com", slug: "x", label: "X" },
  { host: "dailymotion.com", slug: "dailymotion", label: "Dailymotion" },
  { host: "vimeo.com", slug: "vimeo", label: "Vimeo" },
];

/** 모르는 사이트는 도메인을 그대로 보인다. 주소로 읽을 수 없으면 null */
export function platformOf(sourceUrl: string): { slug?: string; label: string } | null {
  if (!URL.canParse(sourceUrl)) {
    return null;
  }
  const host = new URL(sourceUrl).hostname.replace(/^www\./, "");
  return PLATFORMS.find((item) => host === item.host || host.endsWith(`.${item.host}`)) ?? { label: host };
}
