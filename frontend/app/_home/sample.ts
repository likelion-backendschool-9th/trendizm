// 메인페이지의 예시 데이터. API가 아직 없는 블록(오늘의 소식)의 모양을 잡으려고 둔 것이다.
// 많이 찾는 밈·순위·트렌드 아이템·호·불호 평점·피드는 예시가 아니라 백엔드 응답으로 그린다(HomePopular, HomeRanking, HomeItems, HomeRatings, HomeFeed).
// TODO(lookup): 오늘의 소식 API가 생기면 TODAY 대신 응답을 쓴다.

/** 오늘의 소식 한 줄. 강조할 낱말(strong)만 진하게 보인다 */
export type TodayNews = {
  /** 앞에 붙는 태그 글자와 색(p: 보라, m: 민트, y: 노랑) */
  tag: string;
  tone: "p" | "m" | "y";
  before?: string;
  strong: string;
  after: string;
};

export const TODAY = {
  /** 예시 날짜. API가 생기면 응답의 기준일을 쓴다 */
  date: "11.27",
  news: [
    { tag: "문서", tone: "p", strong: "새 밈 문서 21개", after: "가 등록됐어요" },
    { tag: "의견", tone: "m", strong: "럭키비키", after: "에 의견 4개가 더해졌어요" },
    { tag: "순위", tone: "y", before: "YouTube 1위가 ", strong: "AI 활용법", after: "으로 바뀌었어요" },
  ] satisfies TodayNews[],
};
// 메인페이지의 예시 데이터. API가 아직 없는 피드의 모양을 잡으려고 둔 것이다.
// 많이 찾는 밈·최근 밈·순위·트렌드 아이템·호·불호 평점은 예시가 아니라 백엔드 응답으로 그린다.
// TODO(feed): 피드 API가 화면에 연결되면 LONG_VIDEOS·SHORT_VIDEOS 대신 응답을 쓴다.

export type HomeVideo = {
  id: number;
  title: string;
  /** slug는 플랫폼 색 점(page.module.css의 .plat)을 고르는 데 쓴다 */
  platform: { slug: string; label: string };
  /** 숏폼은 채널 이름을 보이지 않는다 */
  channel?: string;
  views: string;
  duration: string;
};

export const LONG_VIDEOS: HomeVideo[] = [
  {
    id: 1,
    title: "생성형 AI, 일상에서 쓰는 법",
    platform: { slug: "youtube", label: "YouTube" },
    channel: "채널 A",
    views: "조회 12.4만",
    duration: "08:24",
  },
  {
    id: 2,
    title: "이번 주 트렌드 한 번에 정리",
    platform: { slug: "vimeo", label: "Vimeo" },
    channel: "채널 B",
    views: "조회 8.1만",
    duration: "12:36",
  },
];

export const SHORT_VIDEOS: HomeVideo[] = [
  {
    id: 3,
    title: "AI 질문 팁",
    platform: { slug: "tiktok", label: "TikTok" },
    views: "조회 12만",
    duration: "00:37",
  },
  {
    id: 4,
    title: "오늘의 밈",
    platform: { slug: "youtube", label: "YouTube" },
    views: "조회 8만",
    duration: "00:31",
  },
];
