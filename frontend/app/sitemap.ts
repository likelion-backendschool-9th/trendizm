import type { MetadataRoute } from "next";
import { SITE_URL } from "@/lib/site";

// sitemap.xml(#242). 누구나 보는 고정 화면만 적는다.
// /ranking은 늘 첫 플랫폼 화면으로 넘어가는 주소라 넣지 않는다(검색엔진은 넘어간 화면을 따라간다).
// 정책 화면(/terms, /privacy-policy, /policy)은 팀 확인 전까지 검색엔진에 알리지 않는다(#253).
// 밈 문서·질문 글·평점 콘텐츠 같은 상세는 API를 불러야 해서 넣지 않는다(빌드 환경에는 백엔드가 없다, frontend/AGENTS.md).

const PATHS = [
  "",
  "/lookup",
  "/lookup/recents",
  "/feed",
  "/rating",
  "/item",
  "/intro",
];

export default function sitemap(): MetadataRoute.Sitemap {
  return PATHS.map((path) => ({ url: `${SITE_URL}${path}` }));
}
