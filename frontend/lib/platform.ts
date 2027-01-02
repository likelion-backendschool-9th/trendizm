/**
 * 사이트 주소 → 플랫폼 색 점(.b-plat의 data-platform)과 이름·첫 화면. 하위 도메인(m.youtube.com)도 같은 플랫폼이다.
 * hideAddress면 원문 주소를 보이지 않고 출처 이름만 보인다. 같은 글의 주소 모양이 여러 가지이고 대부분 로그인해야 열려서,
 * 주소를 보여도 쓸모가 없는 사이트다(페이스북)
 */
type Platform = { slug?: string; label: string; home: string; hideAddress?: boolean };

const PLATFORMS: ({ host: string } & Platform)[] = [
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
  { host: "clien.net", label: "클리앙", home: "https://www.clien.net" },
  { host: "pann.nate.com", label: "네이트판", home: "https://pann.nate.com" },
  { host: "todayhumor.co.kr", label: "오늘의유머", home: "https://www.todayhumor.co.kr" },
  { host: "humoruniv.com", label: "웃긴대학", home: "https://web.humoruniv.com" },
  { host: "mlbpark.donga.com", label: "MLB파크", home: "https://mlbpark.donga.com" },
  { host: "mania.kr", label: "NBA매니아", home: "https://mania.kr" },
  { host: "extmovie.com", label: "익스트림무비", home: "https://extmovie.com" },
  { host: "dogdrip.net", label: "개드립", home: "https://www.dogdrip.net" },
  { host: "inven.co.kr", label: "인벤", home: "https://www.inven.co.kr" },
  { host: "coolenjoy.net", label: "쿨엔조이", home: "https://coolenjoy.net" },
  { host: "bobaedream.co.kr", label: "보배드림", home: "https://www.bobaedream.co.kr" },
  { host: "teamblind.com", label: "블라인드", home: "https://www.teamblind.com/kr" },
  { host: "muko.kr", label: "무코", home: "https://muko.kr" },
  { host: "quasarzone.com", label: "퀘이사존", home: "https://quasarzone.com" },
  { host: "ppomppu.co.kr", label: "뽐뿌", home: "https://www.ppomppu.co.kr" },
  { host: "facebook.com", label: "페이스북", home: "https://www.facebook.com", hideAddress: true },
  { host: "fb.com", label: "페이스북", home: "https://www.facebook.com", hideAddress: true },
  { host: "fb.watch", label: "페이스북", home: "https://www.facebook.com", hideAddress: true },
];

/** 모르는 사이트는 도메인을 그대로 보인다. 주소로 읽을 수 없으면 null */
export function platformOf(sourceUrl: string): Platform | null {
  if (!URL.canParse(sourceUrl)) {
    return null;
  }
  const host = new URL(sourceUrl).hostname.replace(/^www\./, "");
  const found = PLATFORMS.find((item) => host === item.host || host.endsWith(`.${item.host}`));
  if (found) {
    return { slug: found.slug, label: found.label, home: found.home, hideAddress: found.hideAddress };
  }
  return { label: host, home: `https://${host}` };
}
