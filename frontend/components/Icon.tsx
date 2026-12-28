import type { ReactNode } from "react";

// 화면 전체가 같이 쓰는 선 아이콘. 24×24 격자, 선 굵기 1.75, 색은 글자색(currentColor)을 따른다.
// 이모지(🔔 ❤ 🔒)나 화면마다 다른 SVG 대신 이것만 쓴다. 새 아이콘은 ICONS에 추가한다.
// 예: <Icon name="search" />, <Icon name="heart" size={16} />
// 글자 없이 아이콘만 있는 버튼은 버튼에 aria-label을 붙인다(아이콘은 스크린 리더가 읽지 않는다).

const ICONS = {
  // ── 서비스 메뉴 ──
  search: (
    <>
      <circle cx="11" cy="11" r="6.5" />
      <path d="m16 16 4.5 4.5" />
    </>
  ),
  trend: (
    <>
      <path d="m3 16.5 6-6 4 4 8-8" />
      <path d="M15.5 6.5H21V12" />
    </>
  ),
  feed: (
    <>
      <rect x="3" y="5" width="18" height="14" rx="3.5" />
      <path d="M10.2 9.2v5.6L15 12z" fill="currentColor" />
    </>
  ),
  rating: (
    <>
      <path d="M12 20.2C6.5 16.4 3.2 13.3 3.2 9.4A4.6 4.6 0 0 1 12 7.4a4.6 4.6 0 0 1 8.8 2c0 3.9-3.3 7-8.8 10.8z" />
      <path d="M12 7.4v12.8" />
    </>
  ),
  item: (
    <>
      <path d="M5 8h14l-1 12H6z" />
      <path d="M9 8V7a3 3 0 0 1 6 0v1" />
    </>
  ),
  home: <path d="m4 11 8-7 8 7v8a1 1 0 0 1-1 1h-4.5v-6h-5v6H5a1 1 0 0 1-1-1z" />,

  // ── 방향 ──
  "chevron-left": <path d="m15 5-7 7 7 7" />,
  "chevron-right": <path d="m9 5 7 7-7 7" />,
  "chevron-up": <path d="m5 15 7-7 7 7" />,
  "chevron-down": <path d="m5 9 7 7 7-7" />,
  "arrow-left": (
    <>
      <path d="M20 12H4" />
      <path d="m10 6-6 6 6 6" />
    </>
  ),
  "arrow-right": (
    <>
      <path d="M4 12h16" />
      <path d="m14 6 6 6-6 6" />
    </>
  ),
  "arrow-up-right": (
    <>
      <path d="M7 17 17 7" />
      <path d="M8 7h9v9" />
    </>
  ),
  // 순위 변동. 면을 채운 세모
  "caret-up": <path d="M12 7.5 18 16H6z" fill="currentColor" />,
  "caret-down": <path d="M12 16.5 6 8h12z" fill="currentColor" />,
  // 답글 표시(↳)
  reply: (
    <>
      <path d="M6 5v6a3 3 0 0 0 3 3h9" />
      <path d="m14 10 4 4-4 4" />
    </>
  ),

  // ── 행동 ──
  close: (
    <>
      <path d="m6 6 12 12" />
      <path d="M18 6 6 18" />
    </>
  ),
  plus: (
    <>
      <path d="M12 5v14" />
      <path d="M5 12h14" />
    </>
  ),
  minus: <path d="M5 12h14" />,
  check: <path d="m4.5 12.5 5.5 5.5 9.5-11" />,
  edit: (
    <>
      <path d="m4 20 1-4L16 5l3 3L8 19z" />
      <path d="m14 7 3 3" />
    </>
  ),
  trash: (
    <>
      <path d="M5 7h14" />
      <path d="M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2" />
      <path d="m7 7 .8 12a1 1 0 0 0 1 1h6.4a1 1 0 0 0 1-1L17 7" />
    </>
  ),
  share: (
    <>
      <path d="M12 15V4" />
      <path d="m8 8 4-4 4 4" />
      <path d="M5 13v5a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-5" />
    </>
  ),
  link: (
    <>
      <path d="M10 14a4 4 0 0 0 5.66 0l3-3a4 4 0 0 0-5.66-5.66l-1 1" />
      <path d="M14 10a4 4 0 0 0-5.66 0l-3 3a4 4 0 0 0 5.66 5.66l1-1" />
    </>
  ),
  external: (
    <>
      <path d="M13 5h6v6" />
      <path d="m19 5-8.5 8.5" />
      <path d="M10 6H7a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h9a2 2 0 0 0 2-2v-3" />
    </>
  ),
  copy: (
    <>
      <rect x="8" y="8" width="12" height="12" rx="2" />
      <path d="M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2" />
    </>
  ),
  send: (
    <>
      <path d="M20.5 3.5 3.5 10l7 3.5 3.5 7z" />
      <path d="m10.5 13.5 4-4" />
    </>
  ),
  refresh: (
    <>
      <path d="M20 12a8 8 0 1 1-2.6-5.9" />
      <path d="M17.6 2.4v3.9h-3.9" />
    </>
  ),
  logout: (
    <>
      <path d="M10 4H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h4" />
      <path d="m15 8 4 4-4 4" />
      <path d="M19 12H9" />
    </>
  ),
  // 정렬·필터
  sort: (
    <>
      <path d="M4 7h16" />
      <path d="M7 12h10" />
      <path d="M10 17h4" />
    </>
  ),
  // 설정(조절 막대)
  settings: (
    <>
      <path d="M4 7h9" />
      <path d="M19 7h1" />
      <circle cx="16" cy="7" r="2.5" />
      <path d="M4 17h1" />
      <path d="M11 17h9" />
      <circle cx="8" cy="17" r="2.5" />
    </>
  ),
  // 걸레(Lucide mop). 고른 것을 한 번에 지울 때(피드의 클러스터 선택 초기화)
  mop: (
    <>
      <path d="M10 22c2.761 0 5-1.79 5-4-4.42 0-4.08-5-8.5-5a1 1 0 1 0 0 9za3 3 0 0 1-3-3" />
      <path d="M12.5 11.5 22 2" />
      <path d="m6.98 13.02 2.665-2.664a1.21 1.21 0 0 1 1.71 0l2.29 2.288a1.21 1.21 0 0 1 0 1.712l-2.088 2.087" />
    </>
  ),
  list: (
    <>
      <path d="M4 7h16" />
      <path d="M4 12h16" />
      <path d="M4 17h16" />
    </>
  ),
  grid: (
    <>
      <rect x="4" y="4" width="7" height="7" rx="1.5" />
      <rect x="13" y="4" width="7" height="7" rx="1.5" />
      <rect x="4" y="13" width="7" height="7" rx="1.5" />
      <rect x="13" y="13" width="7" height="7" rx="1.5" />
    </>
  ),
  more: (
    <>
      <circle cx="5" cy="12" r="1.4" fill="currentColor" stroke="none" />
      <circle cx="12" cy="12" r="1.4" fill="currentColor" stroke="none" />
      <circle cx="19" cy="12" r="1.4" fill="currentColor" stroke="none" />
    </>
  ),
  // 끌어서 옮기기 손잡이
  grip: (
    <>
      <circle cx="9" cy="6" r="1.3" fill="currentColor" stroke="none" />
      <circle cx="15" cy="6" r="1.3" fill="currentColor" stroke="none" />
      <circle cx="9" cy="12" r="1.3" fill="currentColor" stroke="none" />
      <circle cx="15" cy="12" r="1.3" fill="currentColor" stroke="none" />
      <circle cx="9" cy="18" r="1.3" fill="currentColor" stroke="none" />
      <circle cx="15" cy="18" r="1.3" fill="currentColor" stroke="none" />
    </>
  ),

  // ── 반응 ──
  heart: (
    <path d="M12 20.2C6.5 16.4 3.2 13.3 3.2 9.4A4.6 4.6 0 0 1 12 7.4a4.6 4.6 0 0 1 8.8 2c0 3.9-3.3 7-8.8 10.8z" />
  ),
  "heart-fill": (
    <path
      d="M12 20.2C6.5 16.4 3.2 13.3 3.2 9.4A4.6 4.6 0 0 1 12 7.4a4.6 4.6 0 0 1 8.8 2c0 3.9-3.3 7-8.8 10.8z"
      fill="currentColor"
    />
  ),
  // 완료(lucide circle-check-big과 같은 모양)
  "circle-check-big": (
    <>
      <path d="M21.801 10A10 10 0 1 1 17 3.335" />
      <path d="m9 11 3 3L22 4" />
    </>
  ),
  "thumb-up": (
    <>
      <path d="M8 10.5V20H5a1 1 0 0 1-1-1v-7.5a1 1 0 0 1 1-1z" />
      <path d="m8 10.5 3.6-6.3a1.9 1.9 0 0 1 3.5 1.3L14.4 9H18a2 2 0 0 1 2 2.4l-1.3 6.9a2 2 0 0 1-2 1.7H8" />
    </>
  ),
  "thumb-down": (
    <g transform="rotate(180 12 12)">
      <path d="M8 10.5V20H5a1 1 0 0 1-1-1v-7.5a1 1 0 0 1 1-1z" />
      <path d="m8 10.5 3.6-6.3a1.9 1.9 0 0 1 3.5 1.3L14.4 9H18a2 2 0 0 1 2 2.4l-1.3 6.9a2 2 0 0 1-2 1.7H8" />
    </g>
  ),
  star: <path d="m12 3.5 2.3 5.8 6.3.4-4.9 4 1.6 6.1-5.3-3.4-5.3 3.4 1.6-6.1-4.9-4 6.3-.4z" />,
  "star-fill": (
    <path d="m12 3.5 2.3 5.8 6.3.4-4.9 4 1.6 6.1-5.3-3.4-5.3 3.4 1.6-6.1-4.9-4 6.3-.4z" fill="currentColor" />
  ),
  bookmark: <path d="M6.5 4h11a1 1 0 0 1 1 1v15.5L12 16l-6.5 4.5V5a1 1 0 0 1 1-1z" />,
  "bookmark-fill": (
    <path d="M6.5 4h11a1 1 0 0 1 1 1v15.5L12 16l-6.5 4.5V5a1 1 0 0 1 1-1z" fill="currentColor" />
  ),
  comment: (
    <path d="M4 6.5A2.5 2.5 0 0 1 6.5 4h11A2.5 2.5 0 0 1 20 6.5v8a2.5 2.5 0 0 1-2.5 2.5H10l-4.5 3.5V17A2.5 2.5 0 0 1 4 14.5z" />
  ),
  flag: (
    <>
      <path d="M6 21V4" />
      <path d="M6 5h11l-2 4 2 4H6" />
    </>
  ),

  // ── 대상 ──
  bell: (
    <>
      <path d="M6 16v-5a6 6 0 0 1 12 0v5l1.5 2h-15z" />
      <path d="M10 20.5a2 2 0 0 0 4 0" />
    </>
  ),
  user: (
    <>
      <circle cx="12" cy="8" r="3.5" />
      <path d="M5 20a7 7 0 0 1 14 0" />
    </>
  ),
  users: (
    <>
      <circle cx="9" cy="8.5" r="3" />
      <path d="M3 19.5a6 6 0 0 1 12 0" />
      <path d="M16 5.7a3 3 0 0 1 0 5.6" />
      <path d="M17.5 14.2a6 6 0 0 1 3.5 5.3" />
    </>
  ),
  lock: (
    <>
      <rect x="5" y="10.5" width="14" height="10" rx="2.5" />
      <path d="M8 10.5V8a4 4 0 0 1 8 0v2.5" />
    </>
  ),
  unlock: (
    <>
      <rect x="5" y="10.5" width="14" height="10" rx="2.5" />
      <path d="M8 10.5V8a4 4 0 0 1 7.5-1.9" />
    </>
  ),
  eye: (
    <>
      <path d="M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z" />
      <circle cx="12" cy="12" r="2.8" />
    </>
  ),
  clock: (
    <>
      <circle cx="12" cy="12" r="8.5" />
      <path d="M12 7.5V12l3 2" />
    </>
  ),
  calendar: (
    <>
      <rect x="4" y="5.5" width="16" height="14.5" rx="2.5" />
      <path d="M4 10h16" />
      <path d="M8.5 3.5v4" />
      <path d="M15.5 3.5v4" />
    </>
  ),
  image: (
    <>
      <rect x="3.5" y="5" width="17" height="14" rx="2.5" />
      <circle cx="9" cy="10" r="1.5" />
      <path d="m4 17 5.5-4.5 3.5 3 3-2.5 4 3.5" />
    </>
  ),
  // 그림 지우기(썸네일 지우기 등). image에 빗금을 긋는다
  "image-off": (
    <>
      <rect x="3.5" y="5" width="17" height="14" rx="2.5" />
      <path d="m4 17 5.5-4.5 3.5 3 3-2.5 4 3.5" />
      <path d="M4 3.5 20 20.5" />
    </>
  ),
  play: <path d="M8 5.5v13l10.5-6.5z" fill="currentColor" />,
  globe: (
    <>
      <circle cx="12" cy="12" r="8.5" />
      <path d="M3.5 12h17" />
      <path d="M12 3.5c3 3 3 14 0 17" />
      <path d="M12 3.5c-3 3-3 14 0 17" />
    </>
  ),
  // 클러스터(겹친 층)
  layers: (
    <>
      <path d="m12 4 8 4.5-8 4.5-8-4.5z" />
      <path d="m4 13 8 4.5 8-4.5" />
    </>
  ),
  // ── 평점 대분류 ──
  // 미디어(필름)
  film: (
    <>
      <rect x="3.5" y="4" width="17" height="16" rx="2.5" />
      <path d="M8 4v16" />
      <path d="M16 4v16" />
      <path d="M3.5 9.3H8" />
      <path d="M3.5 14.7H8" />
      <path d="M16 9.3h4.5" />
      <path d="M16 14.7h4.5" />
    </>
  ),
  // 푸드(포크와 나이프)
  utensils: (
    <>
      <path d="M5.5 3.5v5a2.5 2.5 0 0 0 5 0v-5" />
      <path d="M8 3.5v17" />
      <path d="M17.5 20.5v-17c-2.1 1.1-3.3 3.6-3.3 6.8v2.9h3.3" />
    </>
  ),
  // 음악(음표)
  music: (
    <>
      <path d="M9.5 17.5V6l10-2.2v11.7" />
      <path d="M9.5 9.6l10-2.2" />
      <circle cx="7" cy="17.5" r="2.5" />
      <circle cx="17" cy="15.5" r="2.5" />
    </>
  ),
  // 도서·웹툰(펼친 책)
  book: (
    <>
      <path d="M12 6.7c-1.7-1.4-3.9-2.2-6.5-2.2h-2v13h2c2.6 0 4.8.8 6.5 2.2 1.7-1.4 3.9-2.2 6.5-2.2h2v-13h-2c-2.6 0-4.8.8-6.5 2.2z" />
      <path d="M12 6.7v13" />
    </>
  ),
  // 게임(게임 패드)
  gamepad: (
    <>
      <rect x="2.5" y="6.5" width="19" height="11" rx="5.5" />
      <path d="M8 10v4" />
      <path d="M6 12h4" />
      <path d="M14.8 13.5v.01" />
      <path d="M17.5 10.5v.01" />
    </>
  ),
  // 장소(지도 핀)
  pin: (
    <>
      <path d="M12 20.5c-4.3-4.2-6.5-7.5-6.5-10.5a6.5 6.5 0 0 1 13 0c0 3-2.2 6.3-6.5 10.5z" />
      <circle cx="12" cy="10" r="2.3" />
    </>
  ),
  dashboard: (
    <>
      <rect x="4" y="4" width="7" height="9" rx="1.5" />
      <rect x="13" y="4" width="7" height="5" rx="1.5" />
      <rect x="13" y="11" width="7" height="9" rx="1.5" />
      <rect x="4" y="15" width="7" height="5" rx="1.5" />
    </>
  ),
  // 포인트(동전 안의 P)
  point: (
    <>
      <circle cx="12" cy="12" r="8.5" />
      <path d="M10 16V8h2.8a2.4 2.4 0 0 1 0 4.8H10" />
    </>
  ),
  // AI가 만든 내용·AI 검색
  sparkle: (
    <>
      <path d="M11 3c.6 4.2 2.8 6.4 7 7-4.2.6-6.4 2.8-7 7-.6-4.2-2.8-6.4-7-7 4.2-.6 6.4-2.8 7-7z" />
      <path d="M18.5 15.5c.25 1.7 1.1 2.55 2.8 2.8-1.7.25-2.55 1.1-2.8 2.8-.25-1.7-1.1-2.55-2.8-2.8 1.7-.25 2.55-1.1 2.8-2.8z" />
    </>
  ),

  // ── 알림 ──
  info: (
    <>
      <circle cx="12" cy="12" r="8.5" />
      <path d="M12 11v5" />
      <path d="M12 8v.01" />
    </>
  ),
  shield: <path d="M12 3.5 19.5 6v5.6c0 4.3-3 7.5-7.5 8.9-4.5-1.4-7.5-4.6-7.5-8.9V6z" />,
  alert: (
    <>
      <path d="m12 4.5 8.5 14.5h-17z" />
      <path d="M12 10v4" />
      <path d="M12 16.8v.01" />
    </>
  ),
} satisfies Record<string, ReactNode>;

export type IconName = keyof typeof ICONS;

type IconProps = {
  name: IconName;
  /** 가로·세로 크기(px). 기본 20 */
  size?: number;
  /** 선 굵기. 기본 1.75. 14px 이하로 줄일 때는 2로 올린다 */
  strokeWidth?: number;
  className?: string;
};

export default function Icon({ name, size = 20, strokeWidth = 1.75, className }: IconProps) {
  return (
    <svg
      className={className ? `icon ${className}` : "icon"}
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth={strokeWidth}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      focusable="false"
    >
      {ICONS[name]}
    </svg>
  );
}
