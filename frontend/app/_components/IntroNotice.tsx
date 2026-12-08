"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useSyncExternalStore } from "react";
import styles from "@/app/_components/IntroNotice.module.css";
import Icon from "@/components/Icon";
import { hasSeenIntro, markIntroSeen, subscribeIntroSeen } from "@/lib/introSeen";

// 서비스 소개 안내 바(#247). 처음 온 사람이 사용법 슬라이드(/intro)를 찾을 수 있게 한다.
// 홈(/)에서만, 헤더 위에 화면 폭 전체로 한 줄 띄운다(팀 의견: 본문 안보다 레이아웃 위 알림 형태).
// 헤더는 화면 위에 붙어 있고 이 바는 스크롤하면 같이 올라가서, 첫 화면을 계속 가리지 않는다(#222: 첫 화면 연출 대신 따로 된 소개 화면).
// 닫거나 소개 화면을 열면 이 브라우저에서는 다시 보이지 않는다(lib/introSeen.ts).
// 서버에서 그릴 때는 기록을 읽을 수 없어 바를 그리지 않고, 브라우저에서 처음 온 사람일 때만 나타난다.
// 이미 본 사람에게 바가 잠깐 보였다 사라지지 않게 하기 위해서다.

export default function IntroNotice() {
  const pathname = usePathname();
  const seen = useSyncExternalStore(subscribeIntroSeen, hasSeenIntro, () => true);

  /** 닫으면 버튼이 사라져 키보드 초점이 페이지 처음으로 가므로, 홈의 검색 칸으로 옮긴다 */
  function close() {
    markIntroSeen();
    document.querySelector<HTMLInputElement>('form[role="search"] input')?.focus();
  }

  if (pathname !== "/" || seen) {
    return null;
  }
  return (
    <aside className={styles.notice} aria-label="서비스 소개 안내">
      <div className={styles.inner}>
        <span className={styles.icon} aria-hidden="true">
          <Icon name="info" size={18} />
        </span>
        <p className={styles.text}>
          처음 오셨나요? <strong>trendizm</strong>을 어떻게 쓰는지 한눈에 볼 수 있어요.
        </p>
        <Link href="/intro" className={styles.link} onClick={() => markIntroSeen()}>
          사용법 보기 <Icon name="chevron-right" size={16} />
        </Link>
        <button type="button" className={`b-ib ${styles.close}`} aria-label="안내 닫기" onClick={close}>
          <Icon name="close" size={16} />
        </button>
      </div>
    </aside>
  );
}
