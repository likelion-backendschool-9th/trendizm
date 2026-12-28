/** 사이트 주소 → 플랫폼 색 점(.b-plat의 data-platform)과 이름·첫 화면. 하위 도메인(m.youtube.com)도 같은 플랫폼이다 */
const PLATFORMS: { host: string; slug?: string; label: string; home: string }[] = [
  { host: "youtube.com", slug: "youtube", label: "YouTube", home: "https://youtube.com" },
  { host: "youtu.be", slug: "youtube", label: "YouTube", home: "https://youtube.com" },
  { host: "instagram.com", slug: "instagram", label: "Instagram", home: "https://instagram.com" },
  { host: "tiktok.com", slug: "tiktok", label: "TikTok", home: "https://tiktok.com" },
  { host: "threads.net", slug: "threads", label: "Threads", home: "https://threads.net" },
  { host: "threads.com", slug: "threads", label: "Threads", home: "https://threads.com" },
  { host: "x.com", slug: "x", label: "X", home: "https://x.com" },
  { host: "twitter.com", slug: "x", label: "X", home: "https://x.com" },
  { host: "dailymotion.com", slug: "dailymotion", label: "Dailymotion", home: "https://dailymotion.com" },
  { host: "vimeo.com", slug: "vimeo", label: "Vimeo", home: "https://vimeo.com" },
  { host: "dcinside.com", label: "디시인사이드", home: "https://dcinside.com" },
  { host: "theqoo.net", label: "더쿠", home: "https://theqoo.net" },
  { host: "fmkorea.com", label: "에펨코리아", home: "https://fmkorea.com" },
  { host: "instiz.net", label: "인스티즈", home: "https://instiz.net" },
  { host: "ruliweb.com", label: "루리웹", home: "https://ruliweb.com" },
];

/** 모르는 사이트는 도메인을 그대로 보인다. 주소로 읽을 수 없으면 null */
export function platformOf(sourceUrl: string): { slug?: string; label: string; home: string } | null {
  if (!URL.canParse(sourceUrl)) {
    return null;
  }
  const host = new URL(sourceUrl).hostname.replace(/^www\./, "");
  const found = PLATFORMS.find((item) => host === item.host || host.endsWith(`.${item.host}`));
  if (found) {
    return { slug: found.slug, label: found.label, home: found.home };
  }
  return { label: host, home: `https://${host}` };
}
