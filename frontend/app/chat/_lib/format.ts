const DAY_MS = 24 * 60 * 60 * 1000;
const KST_OFFSET_MS = 9 * 60 * 60 * 1000;

/** 한국 시간으로 다음 자정까지 남은 시간(ms) */
export function msUntilKoreanMidnight(): number {
  return DAY_MS - ((Date.now() + KST_OFFSET_MS) % DAY_MS);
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
