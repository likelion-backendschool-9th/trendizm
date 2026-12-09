import type { Metadata, Viewport } from "next";
import { Suspense } from "react";
import IntroNotice from "@/app/_components/IntroNotice";
import SiteFooter from "@/app/_components/SiteFooter";
import SiteHeader from "@/app/_components/SiteHeader";
import SiteSidebar from "@/app/_components/SiteSidebar";
import styles from "@/app/layout.module.css";
import { SITE_DESCRIPTION, SITE_URL } from "@/lib/site";
// 글꼴: Pretendard(npm 패키지를 직접 호스팅). 글자 범위별로 나뉜 파일 중 화면에 쓰인 것만 받는다.
import "pretendard/dist/web/variable/pretendardvariable-dynamic-subset.css";
// 전역 스타일은 이 순서로 불러온다: 토큰 → 태그 기본값 → 공용 클래스(components.css) → b- 공용 클래스(components-b.css)
import "@/styles/tokens.css";
import "@/styles/base.css";
import "@/styles/components.css";
import "@/styles/components-b.css";

// 브라우저 탭과 링크 미리보기에 나오는 이름. 하위 페이지가 title을 정하면 "페이지 이름 | trendizm"으로 붙는다.
// 링크 미리보기 그림은 같은 폴더의 opengraph-image.tsx, 검색엔진 설정은 robots.ts·sitemap.ts(#242).
// metadataBase가 있어야 미리보기 그림 주소가 운영 주소(절대 주소)로 나간다.
export const metadata: Metadata = {
  metadataBase: new URL(SITE_URL),
  title: { default: "trendizm", template: "%s | trendizm" },
  description: SITE_DESCRIPTION,
  openGraph: {
    siteName: "trendizm",
    locale: "ko_KR",
    type: "website",
  },
  twitter: { card: "summary_large_image" },
};

export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
  themeColor: "#ffffff",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="ko">
      <body>
        {/* /admin과 /intro(서비스 소개) 아래에서는 헤더·사이드바·푸터가 스스로 숨는다(siteMenu.ts의 isStandalonePath). */}
        {/* 셋 다 현재 주소(usePathname)를 읽는다. /lookup/[slug]처럼 주소가 요청 때 정해지는 */}
        {/* 페이지에서는 미리 그릴 수 없어서 Suspense로 감싸 요청 시점에 그리게 한다. */}
        {/* 홈에 처음 온 사람에게만 서비스 소개 안내 알림을 잠깐 띄운다(#247). 주소를 읽어서 같이 Suspense로 감싼다 */}
        <Suspense fallback={null}>
          <IntroNotice />
        </Suspense>
        <Suspense fallback={null}>
          <SiteHeader />
        </Suspense>
        <div className={styles.shell}>
          {/* 사이드바가 보이는 화면에서만 요청 시점까지 미뤄지므로(관리자·로그인 화면은 미리 그려진다) 같은 폭을 비워 둔다 */}
          <Suspense fallback={<div aria-hidden className={styles.sidebarSpace} />}>
            <SiteSidebar />
          </Suspense>
          <div className={styles.main}>
            {/* 본문이 남는 높이를 채워 푸터를 화면 아래로 민다. */}
            <div className={styles.content}>{children}</div>
            <Suspense fallback={null}>
              <SiteFooter />
            </Suspense>
          </div>
        </div>
      </body>
    </html>
  );
}
