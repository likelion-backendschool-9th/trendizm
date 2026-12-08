import type { Metadata } from "next";
import Link from "next/link";
import styles from "@/app/intro/page.module.css";
import IntroSlides from "@/app/intro/_components/IntroSlides";

// 서비스 소개. 처음 온 사람이 사이트를 어떻게 쓰는지 슬라이드로 넘겨 본다(푸터 "서비스 소개").
// 사이트 안내 없이 소개만 보이는 따로 선 화면이라 공통 헤더·사이드바·푸터를 숨기고(siteMenu.ts의 isStandalonePath),
// 따로 머리글도 두지 않는다. 사이트로 들어가는 길은 장마다 있는 "써 보기"와, 어느 장에서든 누를 수 있는 오른쪽 위 "건너뛰기"(홈)다.
// 슬라이드마다 기능을 흉내 낸 작은 화면이 움직이며 쓰는 흐름을 보여 주고, "써 보기"로 그 기능 화면에 간다.
// 미니 화면은 실제 데이터가 아니라 예시다. 스크린샷을 쓰지 않아 화면이 바뀌어도 다시 찍지 않아도 된다.

export const metadata: Metadata = {
  title: "서비스 소개",
};

export default function IntroPage() {
  return (
    <div className={styles.screen}>
      <main className={`b-page ${styles.page}`}>
        <div className={`b-wrap ${styles.wrap}`}>
          <header className={styles.head}>
            <div className={styles.headText}>
              <p className="b-eyebrow">서비스 소개</p>
              <h1 className="b-h-page b-h-page-lg">trendizm, 이렇게 써 보세요</h1>
              <p className="b-sub">넘겨 보면서 기능마다 어떻게 쓰는지 확인하고, 마음에 드는 기능은 바로 써 보세요.</p>
            </div>
            <Link href="/" className={`b-btn b-btn-ghost b-btn-sm ${styles.skip}`}>
              건너뛰기
            </Link>
          </header>
          <IntroSlides />
        </div>
      </main>
    </div>
  );
}
