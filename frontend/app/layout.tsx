import type { Metadata } from "next";
import { Geist, Geist_Mono } from "next/font/google";
import { Suspense } from "react";
import SiteFooter from "@/app/_components/SiteFooter";
import SiteHeader from "@/app/_components/SiteHeader";
import "./globals.css";

const geistSans = Geist({
  variable: "--font-geist-sans",
  subsets: ["latin"],
});

const geistMono = Geist_Mono({
  variable: "--font-geist-mono",
  subsets: ["latin"],
});

// 브라우저 탭과 링크 미리보기에 나오는 이름. 하위 페이지가 title을 정하면 "페이지 이름 | trendizm"으로 붙는다.
export const metadata: Metadata = {
  title: { default: "trendizm", template: "%s | trendizm" },
  description: "유행어와 밈의 뜻과 출처를 쉽게 찾고 공유하는 트렌드 검색 커뮤니티",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="ko" className={`${geistSans.variable} ${geistMono.variable}`}>
      <body>
        {/* /admin 아래에서는 헤더와 푸터가 스스로 숨는다. */}
        {/* 둘 다 현재 주소(usePathname)를 읽는다. /lookup/[slug]처럼 주소가 요청 때 정해지는 */}
        {/* 페이지에서는 미리 그릴 수 없어서 Suspense로 감싸 요청 시점에 그리게 한다. */}
        <Suspense fallback={null}>
          <SiteHeader />
        </Suspense>
        {/* 본문이 남는 높이를 채워 푸터를 화면 아래로 민다. */}
        <div style={{ flex: 1 }}>{children}</div>
        <Suspense fallback={null}>
          <SiteFooter />
        </Suspense>
      </body>
    </html>
  );
}
