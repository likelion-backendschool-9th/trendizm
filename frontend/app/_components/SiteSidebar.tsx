"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import styles from "@/app/_components/SiteSidebar.module.css";
import { isAdminPath, isAuthPath, isUnder, SITE_MENU } from "@/app/_components/siteMenu";
import Icon, { type IconName } from "@/components/Icon";

// 공통 사이드바. 데스크톱(1024px 이상)에서 헤더 아래 왼쪽에 붙어 따라온다.
// 구성: 서비스 메뉴 → 지금 많이 찾는 단어 → 내 공간(마이페이지, 저장한 콘텐츠와 보관함 항목들).
// 폭·여백·항목 높이·글자 크기는 SiteSidebar.module.css 머리말에 적혀 있다.
// 관리자 화면과 로그인·회원가입·비밀번호 찾기·탈퇴 완료 화면에서는 보이지 않는다. 1023px 이하에서는 CSS가 숨기고,
// 767px 이하에서는 하단 고정 내비가 같은 메뉴를 보여 준다(768~1023px에는 메뉴가 없다).

type SidebarLink = {
  label: string;
  icon: IconName;
  /** 아직 화면이 없으면 비워 둔다. 눌리지 않고 '준비 중'이 붙는다 */
  href?: string;
};

// 내 공간: 마이페이지·저장한 콘텐츠 + 보관함 항목(저장한 밈, 열어본 아이템, 내 포인트, 최근 본 밈)
// TODO(mypage): 저장한 밈, 열어본 아이템, 최근 본 밈 화면이 생기면 href를 넣는다.
const MY_LINKS: SidebarLink[] = [
  { label: "마이페이지", icon: "user", href: "/mypage" },
  { label: "저장한 콘텐츠", icon: "bookmark", href: "/mypage/saved" },
  { label: "열어본 아이템", icon: "unlock" },
  { label: "내 포인트", icon: "point", href: "/mypage/points" },
  { label: "최근 본 밈", icon: "clock" },
];

type HotWord = {
  word: string;
  /** 순위 변화. 양수는 오른 칸 수, 음수는 내린 칸 수, 0은 그대로 */
  change: number;
};

// TODO(lookup): 인기 검색어 API가 생기면 이 예시 데이터 대신 응답을 쓴다.
const HOT_WORDS: HotWord[] = [
  { word: "럭키비키", change: 2 },
  { word: "두쫀쿠", change: 5 },
  { word: "킹받네", change: -1 },
  { word: "알잘딱깔센", change: 0 },
  { word: "폼 미쳤다", change: 3 },
];

export default function SiteSidebar() {
  const pathname = usePathname();

  if (isAdminPath(pathname) || isAuthPath(pathname)) {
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
          <ol className={styles.hotList}>
            {HOT_WORDS.map((hot, index) => (
              <li key={hot.word}>
                <Link href={`/lookup/${encodeURIComponent(hot.word)}`} className={styles.hot}>
                  <span className={`num ${styles.hotRank}`}>{index + 1}</span>
                  <span className={`truncate ${styles.hotWord}`}>{hot.word}</span>
                  <HotChange change={hot.change} />
                </Link>
              </li>
            ))}
          </ol>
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

/** 순위 변화. 색만으로 알리지 않게 기호와 숫자를 같이 쓰고, 스크린 리더에는 말로 읽어 준다 */
function HotChange({ change }: { change: number }) {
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
