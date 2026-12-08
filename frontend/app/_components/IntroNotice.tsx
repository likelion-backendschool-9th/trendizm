"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useRef, useState, useSyncExternalStore, type AnimationEvent, type CSSProperties, type FocusEvent } from "react";
import styles from "@/app/_components/IntroNotice.module.css";
import Icon from "@/components/Icon";
import { useLoginMember } from "@/app/_components/useLoginMember";
import { hasSeenIntro, markIntroSeen, subscribeIntroSeen } from "@/lib/introSeen";

// 서비스 소개 안내 알림(#247). 처음 온 사람이 사용법 슬라이드(/intro)를 찾을 수 있게 한다.
// 홈(/)에서만 잠깐 떴다가 저절로 사라진다(팀 의견: 잠깐 나왔다 사라지는 알림).
// 헤더 자리에 좌우를 채워 겹쳐 뜬다(데스크톱은 한 줄). 잠깐이라 헤더를 가려도 괜찮다고 정했다.
// 로그인한 사람은 처음 온 사람이 아니므로 띄우지 않고, 본 것으로 기록해 다음부터는 로그인 확인 요청도 하지 않는다.
// 로그인 확인이 끝나 로그인하지 않은 것으로 나온 뒤에만 나타나고, 그때부터 시간을 센다.
// 아래 막대가 남은 시간을 보여 주고, 마우스를 올리거나 키보드 초점이 들어오면 멈춘다(읽거나 누를 시간을 준다).
// 다 지나가거나, 닫거나, 소개 화면을 열면 이 브라우저에서는 다시 보이지 않는다(lib/introSeen.ts).
// 서버에서 그릴 때는 기록을 읽을 수 없어 그리지 않고, 브라우저에서 처음 온 사람일 때만 나타난다.

/** 떠 있는 시간(ms). 아래 막대의 애니메이션 길이도 이 값을 쓴다 */
const SHOW_MS = 7000;

export default function IntroNotice() {
  const pathname = usePathname();
  const seen = useSyncExternalStore(subscribeIntroSeen, hasSeenIntro, () => true);
  const [paused, setPaused] = useState(false);
  const [leaving, setLeaving] = useState(false);
  /** 멈췄다 다시 갈 때 이어서 세도록 남은 시간을 기억한다 */
  const remaining = useRef(SHOW_MS);

  const candidate = pathname === "/" && !seen;
  const member = useLoginMember(candidate);
  const visible = candidate && member === null;

  useEffect(() => {
    if (candidate && member) {
      markIntroSeen();
    }
  }, [candidate, member]);

  useEffect(() => {
    if (!visible || paused || leaving) {
      return;
    }
    const startedAt = Date.now();
    const timer = window.setTimeout(() => setLeaving(true), remaining.current);
    return () => {
      window.clearTimeout(timer);
      remaining.current -= Date.now() - startedAt;
    };
  }, [visible, paused, leaving]);

  /** 사라지는 애니메이션이 끝나면 본 것으로 기록한다. 안쪽 막대의 애니메이션은 무시한다 */
  function handleAnimationEnd(event: AnimationEvent<HTMLElement>) {
    if (leaving && event.target === event.currentTarget) {
      markIntroSeen();
    }
  }

  /** 닫으면 버튼이 사라져 키보드 초점이 페이지 처음으로 가므로, 홈의 검색 칸으로 옮긴다 */
  function close() {
    markIntroSeen();
    document.querySelector<HTMLInputElement>('form[role="search"] input')?.focus();
  }

  /** 링크에서 닫기 버튼으로 초점이 옮겨 갈 때는 계속 멈춰 둔다 */
  function handleBlur(event: FocusEvent<HTMLElement>) {
    if (!event.currentTarget.contains(event.relatedTarget)) {
      setPaused(false);
    }
  }

  if (!visible) {
    return null;
  }
  return (
    <aside
      role="status"
      aria-label="서비스 소개 안내"
      className={styles.notice}
      data-leaving={leaving ? "" : undefined}
      style={{ "--intro-ms": `${SHOW_MS}ms` } as CSSProperties}
      onMouseEnter={() => setPaused(true)}
      onMouseLeave={() => setPaused(false)}
      onFocus={() => setPaused(true)}
      onBlur={handleBlur}
      onAnimationEnd={handleAnimationEnd}
    >
      <span className={styles.icon} aria-hidden="true">
        <Icon name="info" size={20} />
      </span>
      <div className={styles.body}>
        <p className={styles.title}>처음 오셨나요?</p>
        <p className={styles.text}>trendizm을 어떻게 쓰는지 한눈에 볼 수 있어요.</p>
        <Link href="/intro" className={styles.link} onClick={() => markIntroSeen()}>
          사용법 보기 <Icon name="chevron-right" size={16} />
        </Link>
      </div>
      <button type="button" className={styles.close} aria-label="안내 닫기" onClick={close}>
        <Icon name="close" size={18} />
      </button>
      <span className={styles.progress} data-paused={paused ? "" : undefined} aria-hidden="true" />
    </aside>
  );
}
