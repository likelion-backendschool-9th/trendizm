// 정책 화면의 이름과 주소(#213). 푸터와 마이페이지처럼 링크만 필요한 곳은 이 파일만 가져와,
// 정책 전문(lib/policies.ts)이 모든 화면의 번들에 들어가지 않게 한다.

export const POLICY_LINKS = {
  terms: { title: "이용약관", href: "/terms" },
  privacy: { title: "개인정보 처리방침", href: "/privacy-policy" },
  policy: { title: "운영정책", href: "/policy" },
} as const;

/** 푸터·정책 화면 탭에 보이는 순서 */
export const POLICY_LINK_LIST = [POLICY_LINKS.terms, POLICY_LINKS.privacy, POLICY_LINKS.policy];
