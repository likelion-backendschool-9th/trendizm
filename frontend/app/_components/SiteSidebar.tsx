"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useState } from "react";
import styles from "@/app/_components/SiteSidebar.module.css";
import { isAuthPath, isStandalonePath, isUnder, SITE_MENU } from "@/app/_components/siteMenu";
import Icon, { type IconName } from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { lookupHref } from "@/lib/lookupLinks";
import { POPULAR_SEARCHES_PATH, type PopularSearch } from "@/lib/popularSearches";

// 공통 사이드바. 데스크톱(1024px 이상)에서 헤더 아래 왼쪽에 붙어 따라온다.
// 구성: 서비스 메뉴 → 지금 많이 찾는 단어(인기 검색어 API, lib/popularSearches.ts) → 내 공간(마이페이지, 저장한 콘텐츠와 보관함 항목들).
// 폭·여백·항목 높이·글자 크기는 SiteSidebar.module.css 머리말에 적혀 있다.
// 관리자 화면과 로그인·회원가입·비밀번호 찾기·탈퇴 완료 화면에서는 보이지 않는다. 1023px 이하에서는 CSS가 숨기고,
// 그때는 하단 고정 내비(SiteHeader.tsx)가 같은 메뉴를 보여 준다.

type SidebarLink = {
  label: string;
  icon: IconName;
  /** 아직 화면이 없으면 비워 둔다. 눌리지 않고 '준비 중'이 붙는다 */
  href?: string;
};

// 내 공간: 마이페이지·저장한 콘텐츠 + 보관함 항목(열어본 아이템, 내 포인트, 최근 본 밈)
// 저장한 밈은 따로 두지 않고 저장한 콘텐츠의 "밈" 탭(/mypage/saved?type=meme)에서 본다(#229).
// TODO(mypage): 열어본 아이템 화면이 생기면 href를 넣는다.
const MY_LINKS: SidebarLink[] = [
  { label: "마이페이지", icon: "user", href: "/mypage" },
  { label: "저장한 콘텐츠", icon: "bookmark", href: "/mypage/saved" },
  { label: "열어본 아이템", icon: "unlock" },
  { label: "내 포인트", icon: "point", href: "/mypage/points" },
  { label: "최근 본 밈", icon: "clock", href: "/mypage/recent" },
];

export default function SiteSidebar() {
  const pathname = usePathname();

  if (isStandalonePath(pathname) || isAuthPath(pathname)) {
    return null;
  }

  return (
    <aside className={styles.sidebar} aria-label="주 메뉴">
      <div className={styles.content}>
        <nav className={styles.section} aria-label="서비스 메뉴">
          <ul className={styles.menuList}>
            <li>
              <Link href="/" aria-current={pathname === "/" ? "page" : undefined} className={styles.menu}>
                <Icon name="home" size={24} />
                <span>홈</span>
              </Link>
            </li>
            {SITE_MENU.map((item) => (
              <li key={item.href}>
                <Link
                  href={item.href}
                  aria-current={isUnder(pathname, item.href) ? "page" : undefined}
                  className={styles.menu}
                >
                  <Icon name={item.icon} size={24} />
                  <span>{item.label}</span>
                </Link>
              </li>
            ))}
          </ul>
        </nav>

        <section className={styles.section} aria-labelledby="sidebar-hot">
          <div className={styles.sectionHead}>
            <h2 id="sidebar-hot" className={styles.sectionTitle}>
              지금 많이 찾는 단어
            </h2>
          </div>
          <HotWords />
        </section>

        <nav className={styles.section} aria-labelledby="sidebar-my">
          <div className={styles.sectionHead}>
            <h2 id="sidebar-my" className={styles.sectionTitle}>
              내 공간
            </h2>
          </div>
          <ul className={styles.menuList}>
            {MY_LINKS.map((item) => (
              <li key={item.label}>
                {item.href ? (
                  <Link
                    href={item.href}
                    // 로그인 전에도 보이는 로그인 필요 화면 링크라 미리 불러오지 않는다(누를 때 proxy.ts가 로그인을 확인하게)
                    prefetch={false}
                    // 마이페이지 첫 화면은 하위 화면(저장한 콘텐츠, 내 포인트)에서는 고른 것으로 치지 않는다
                    aria-current={pathname === item.href ? "page" : undefined}
                    className={styles.menu}
                  >
                    <Icon name={item.icon} size={24} />
                    <span>{item.label}</span>
                  </Link>
                ) : (
                  <span className={styles.menu} aria-disabled="true">
                    <Icon name={item.icon} size={24} />
                    <span>{item.label}</span>
                    <span className={styles.soon}>준비 중</span>
                  </span>
                )}
              </li>
            ))}
          </ul>
        </nav>
      </div>
    </aside>
  );
}

/**
 * 지금 많이 찾는 단어. 사이드바는 화면을 옮겨도 다시 그려지지 않아서 처음 그릴 때 한 번만 받는다(백엔드도 5분 동안 같은 결과를 준다).
 * 받는 동안은 비워 두고, 실패하거나 아직 집계가 없으면 안내 한 줄을 보인다.
 * 로그인 없이 부르는 공개 API지만 만료된 토큰이 붙으면 401이 오므로, 그때 로그인 화면으로 보내지 않는다(redirectOnUnauthorized: false)
 */
function HotWords() {
  const [popular, setPopular] = useState<PopularSearch[] | "error" | null>(null);

  useEffect(() => {
    let active = true;
    apiFetch<PopularSearch[]>(POPULAR_SEARCHES_PATH, { redirectOnUnauthorized: false })
      .then((result) => active && setPopular(result))
      .catch(() => active && setPopular("error"));
    return () => {
      active = false;
    };
  }, []);

  // 불러오는 동안 목록(5줄) 높이의 빈 자리를 둔다. 비워 두면 응답이 왔을 때 아래 "내 공간"이 한꺼번에 밀려 잘못 누를 수 있다
  if (popular === null) {
    return <div className={styles.hotLoading} aria-hidden="true" />;
  }
  if (popular === "error" || popular.length === 0) {
    return (
      <p className={styles.hotEmpty}>{popular === "error" ? "지금은 불러오지 못했어요" : "아직 집계된 검색어가 없어요"}</p>
    );
  }
  return (
    <ol className={styles.hotList}>
      {popular.map((hot) => (
        <li key={hot.keyword}>
          <Link href={lookupHref(hot.keyword)} className={styles.hot}>
            <span className={`num ${styles.hotRank}`}>{hot.rank}</span>
            <span className={`truncate ${styles.hotWord}`}>{hot.keyword}</span>
            <HotChange change={hot.change} newEntry={hot.newEntry} />
          </Link>
        </li>
      ))}
    </ol>
  );
}

/** 순위 변화. 색만으로 알리지 않게 기호와 숫자를 같이 쓰고, 스크린 리더에는 말로 읽어 준다. 새로 오른 단어는 NEW */
function HotChange({ change, newEntry }: { change: number; newEntry: boolean }) {
  if (newEntry) {
    return (
      <span className={`num ${styles.hotChange}`} data-direction="new">
        <span aria-hidden="true">NEW</span>
        <span className="sr-only">새로 오름</span>
      </span>
    );
  }
  if (change === 0) {
    return (
      <span className={styles.hotChange}>
        <span aria-hidden="true">–</span>
        <span className="sr-only">변동 없음</span>
      </span>
    );
  }
  const up = change > 0;
  return (
    <span className={`num ${styles.hotChange}`} data-direction={up ? "up" : "down"}>
      <span aria-hidden="true">
        {up ? "▲" : "▼"}
        {Math.abs(change)}
      </span>
      <span className="sr-only">
        {Math.abs(change)}계단 {up ? "상승" : "하락"}
      </span>
    </span>
  );
}
