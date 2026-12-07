import type { Metadata } from "next";
import Link from "next/link";
import styles from "@/app/intro/page.module.css";
import IntroSlides from "@/app/intro/_components/IntroSlides";
import Logo from "@/components/Logo";

// 서비스 소개. 처음 온 사람이 사이트를 어떻게 쓰는지 슬라이드로 넘겨 본다(푸터 "서비스 소개").
// 사이트 안내 없이 소개만 보이는 따로 선 화면이라 공통 헤더·사이드바·푸터를 숨기고(siteMenu.ts의 isStandalonePath),
// 위에 로고와 "trendizm 시작하기"만 둔다.
// 슬라이드마다 기능을 흉내 낸 작은 화면이 움직이며 쓰는 흐름을 보여 주고, "써 보기"로 그 기능 화면에 간다.
// 미니 화면은 실제 데이터가 아니라 예시다. 스크린샷을 쓰지 않아 화면이 바뀌어도 다시 찍지 않아도 된다.

export const metadata: Metadata = {
  title: "서비스 소개",
};

export default function IntroPage() {
  return (
    <div className={styles.screen}>
      <header className={styles.top}>
        <Link href="/" aria-label="trendizm 홈" className={styles.logo}>
          <Logo size={26} flow priority />
        </Link>
        <Link href="/" className="b-btn b-btn-pri b-btn-sm">
          trendizm 시작하기
        </Link>
      </header>
      <main className={`b-page ${styles.page}`}>
        <div className={`b-wrap ${styles.wrap}`}>
          <header className={styles.head}>
            <p className="b-eyebrow">서비스 소개</p>
            <h1 className="b-h-page b-h-page-lg">trendizm, 이렇게 써 보세요</h1>
            <p className="b-sub">넘겨 보면서 기능마다 어떻게 쓰는지 확인하고, 마음에 드는 기능은 바로 써 보세요.</p>
          </header>
          <IntroSlides />
        </div>
      </main>
    </div>
  );
}
