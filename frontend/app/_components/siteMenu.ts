import type { IconName } from "@/components/Icon";

// 헤더와 사이드바, 푸터, 메인페이지가 함께 쓰는 서비스 메뉴와 경로 판별.

export type SiteMenuItem = {
  label: string;
  /** 모바일 하단 내비에 쓰는 짧은 이름 */
  short: string;
  href: string;
  icon: IconName;
  /** 메인페이지 바로가기와 푸터에 쓰는 한 줄 소개 */
  description: string;
};

export const SITE_MENU: SiteMenuItem[] = [
  {
    label: "밈 검색",
    short: "검색",
    href: "/lookup",
    icon: "search",
    description: "검색해도 안 나오는 밈의 뜻과 출처",
  },
  {
    label: "트렌드 순위",
    short: "트렌드",
    href: "/ranking",
    icon: "trend",
    description: "플랫폼별 인기 키워드 순위",
  },
  {
    label: "트렌드 피드",
    short: "피드",
    href: "/feed",
    icon: "feed",
    description: "내 관심사에 맞춘 롱폼·숏폼",
  },
  {
    label: "호·불호 평점",
    short: "평점",
    href: "/rating",
    icon: "rating",
    description: "좋아한 사람과 싫어한 사람의 이유",
  },
  {
    label: "트렌드 아이템",
    short: "아이템",
    href: "/item",
    icon: "item",
    description: "물어보고 추천받는 요즘 물건",
  },
];

// href 자신이거나 그 하위 경로면 true
export function isUnder(pathname: string, href: string) {
  return pathname === href || pathname.startsWith(`${href}/`);
}

// 관리자 화면에서는 공통 헤더와 푸터를 보이지 않는다.
export function isAdminPath(pathname: string) {
  return isUnder(pathname, "/admin");
}

// 서비스 소개(/intro)는 사이트 안내 없이 소개만 보이는 따로 선 화면이다. 관리자 화면처럼 헤더·사이드바·푸터를 모두 숨긴다.
export function isStandalonePath(pathname: string) {
  return isAdminPath(pathname) || isUnder(pathname, "/intro");
}

// 로그인·로그인 확인·회원가입·비밀번호 찾기·탈퇴 완료 화면에서는 사이드바를 보이지 않는다(가운데 폼이나 안내 하나만 두는 화면이다).
const LOGIN_CHECK_PATH = "/login-check";
const AUTH_PATHS = ["/login", LOGIN_CHECK_PATH, "/signup", "/forgot-password", "/withdrawn"];

export function isAuthPath(pathname: string) {
  return AUTH_PATHS.some((href) => isUnder(pathname, href));
}

// 로그인 상태를 다시 확인하는 화면(#346). 로그인했는지 모르므로 헤더의 계정 버튼을 보이지 않는다.
export function isLoginCheckPath(pathname: string) {
  return pathname === LOGIN_CHECK_PATH;
}
