"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useRef, useState, type ReactNode } from "react";
import styles from "@/app/mypage/_components/MypageShell.module.css";
import Icon, { type IconName } from "@/components/Icon";
import { logout } from "@/lib/logout";

export type MypageMenuItem = {
  label: string;
  href: string;
  // 메뉴 이름 앞의 아이콘
  icon: IconName;
  // 경로 아래에 보이는 화면 설명
  description: string;
  // 이 메뉴에서 들어가는 하위 화면. 메뉴에는 보이지 않고, 그 화면에서도 이 메뉴가 고른 것으로 보인다. 예: 개인정보 설정 → 회원 탈퇴
  subpages?: MypageSubpage[];
};

export type MypageSubpage = {
  label: string;
  href: string;
  description: string;
};

type MypageShellProps = {
  menu: MypageMenuItem[];
  children: ReactNode;
};

// 마이페이지 공통 틀: 경로, 화면 설명, 왼쪽 메뉴.
// 현재 주소로 경로와 선택된 메뉴를 정해야 해서 클라이언트 컴포넌트로 둔다.
// 1024px 이상에서는 메뉴가 왼쪽에 붙어 따라오고, 그보다 좁으면 본문 위의 가로 탭 줄이 된다(같은 마크업을 CSS로 바꾼다).
export default function MypageShell({ menu, children }: MypageShellProps) {
  const pathname = usePathname();
  const current =
    menu.find((item) => item.href === pathname || item.subpages?.some((sub) => sub.href === pathname)) ?? menu[0];
  // 하위 화면(회원 탈퇴 등)이면 경로를 한 단계 더 보이고 설명도 그 화면의 것을 쓴다
  const subpage = current.subpages?.find((sub) => sub.href === pathname);
  const [home] = menu;
  const menuListRef = useRef<HTMLUListElement>(null);
  const [loggingOut, setLoggingOut] = useState(false);

  // 가로 탭 줄에서는 뒤쪽 메뉴가 화면 밖에 있다. 고른 메뉴가 보이도록 탭 줄만 좌우로 민다.
  // 세로 메뉴(데스크톱)는 좌우로 넘치지 않아 아무 일도 일어나지 않는다.
  useEffect(() => {
    const list = menuListRef.current;
    const selected = list?.querySelector<HTMLElement>('[aria-current="page"]');
    if (!list || !selected) return;
    const listBox = list.getBoundingClientRect();
    const selectedBox = selected.getBoundingClientRect();
    list.scrollLeft += selectedBox.left - listBox.left - (listBox.width - selectedBox.width) / 2;
  }, [pathname]);

  return (
    <div className="page container">
      <header className={styles.head}>
        <nav aria-label="경로" className="breadcrumb">
          <Link href="/">홈</Link>
          {/* 홈의 하위 화면(최근 본 밈)에서는 마지막 항목만 현재 화면이다 */}
          <Link href={home.href} aria-current={current === home && !subpage ? "page" : undefined}>
            마이페이지
          </Link>
          {current !== home &&
            (subpage ? (
              <Link href={current.href}>{current.label}</Link>
            ) : (
              <span aria-current="page">{current.label}</span>
            ))}
          {subpage && <span aria-current="page">{subpage.label}</span>}
        </nav>
        <p className={styles.desc}>{(subpage ?? current).description}</p>
      </header>

      <div className={styles.layout}>
        <nav aria-label="마이페이지 메뉴" className={styles.menu}>
          <ul ref={menuListRef} className={styles.menuList}>
            {menu.map((item) => {
              const selected = item === current;

              return (
                <li key={item.href}>
                  <Link href={item.href} aria-current={selected ? "page" : undefined} className={styles.menuLink}>
                    <Icon name={item.icon} size={18} />
                    {item.label}
                  </Link>
                </li>
              );
            })}
            <li className={styles.logout}>
              {/* 헤더의 로그아웃과 같다(lib/logout.ts). 두 번 눌러 요청이 겹치지 않게 누르면 막는다 */}
              <button
                type="button"
                className={styles.menuLink}
                disabled={loggingOut}
                onClick={() => {
                  setLoggingOut(true);
                  void logout();
                }}
              >
                <Icon name="logout" size={18} />
                로그아웃
              </button>
            </li>
          </ul>
        </nav>

        <div className={styles.content}>{children}</div>
      </div>
    </div>
  );
}
