import type { MetadataRoute } from "next";
import { SITE_URL } from "@/lib/site";

// robots.txt(#242). 누구나 보는 화면만 검색엔진에 열고, 로그인해야 쓰는 화면·관리자·API는 뺀다.
// 검색 결과에서 빼는 것일 뿐 접근을 막는 것은 아니다(막는 건 로그인과 proxy.ts가 한다).

export default function robots(): MetadataRoute.Robots {
  return {
    rules: {
      userAgent: "*",
      allow: "/",
      disallow: [
        "/api/",
        "/admin",
        "/mypage",
        "/chat",
        "/login",
        "/signup",
        "/forgot-password",
        "/withdrawn",
        "/item/new",
        "/lookup/*/new",
      ],
    },
    sitemap: `${SITE_URL}/sitemap.xml`,
  };
}
