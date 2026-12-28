"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useState } from "react";
import styles from "@/app/_components/SiteHeader.module.css";
import NotificationBell, { useUnreadCount } from "@/app/_components/NotificationBell";
import { isLoginCheckPath, isStandalonePath, isUnder, SITE_MENU } from "@/app/_components/siteMenu";
import { useLoginMember } from "@/app/_components/useLoginMember";
import Icon from "@/components/Icon";
import Logo from "@/components/Logo";
import { logout } from "@/lib/logout";

// 와이어프레임: 공통 · 헤더 (header)
// 현재 주소로 관리자 화면 여부와 선택된 메뉴를 정해야 해서 클라이언트 컴포넌트로 둔다.
// 로그인했으면 로그인/회원가입 대신 알림, 닉네임(마이페이지), 로그아웃을 보인다. 관리자(role ADMIN)면 관리자 화면 링크도 보인다(#292).
// 링크를 숨기는 것은 편의이고, 관리자가 아니면 막는 것은 proxy.ts(404)다.
// 로그인 여부는 처음 그릴 때 한 번 /api/auth/me로 확인한다. 로그인·가입·로그아웃은 전체 이동을 하므로 그때 다시 확인된다.
// 로그인 확인 화면(/login-check)에서는 확인하지 않고 계정 버튼을 비워 둔다. 로그인 버튼이 보이면 로그인이 풀린 것처럼 보이고, 확인은 그 화면이 한다(#346).
// 안 읽은 알림 수(SSE 연결)는 여기서 한 번만 받아 두 알림 버튼에 넘긴다.
// 데스크톱·모바일 헤더를 둘 다 그리고 CSS로 하나를 숨기므로, 알림 버튼마다 연결하면 탭 하나가 연결을 2개 연다.
// 와이어프레임에 없던 것: 알림(종 아이콘). WBS 11.2·11.6으로 추가된 기능이고 로그인했을 때만 보인다(NotificationBell.tsx).
// 모바일 헤더는 왼쪽에 홈 버튼(로고 마크), 오른쪽에 로그인(로그인했으면 알림·마이페이지·[관리자면 관리자 화면]·로그아웃)을 둔다. 화면 위에 붙어 있다가 아래로 내리면 숨고 위로 올리면 다시 나온다.
// 데스크톱 헤더는 화면 폭을 다 쓰고, 그 아래 왼쪽에 사이드바(SiteSidebar.tsx)가 붙는다. 크기·여백은 SiteHeader.module.css 머리말 참고.

/** 로그아웃은 미리 불러오기(prefetch)로 실행되지 않게 링크가 아닌 버튼 + POST로 둔다. */
function LogoutButton({ className = "" }: { className?: string }) {
  const [pending, setPending] = useState(false);
  return (
    <button
      type="button"
      className={`btn btn-ghost btn-sm btn-pill ${className}`}
      disabled={pending}
      onClick={() => {
        setPending(true);
        void logout();
      }}
    >
      로그아웃
    </button>
  );
}

/** 이만큼(px)보다 적게 움직인 스크롤은 무시한다(손가락 떨림, 주소창이 접히는 움직임) */
const SCROLL_TOLERANCE = 6;
/** 화면 맨 위에서 이만큼(px) 안에서는 헤더를 늘 보인다. 모바일 헤더 높이와 같다 */
const ALWAYS_SHOWN_UNTIL = 56;

/**
 * 아래로 내리는 동안 true, 위로 올리면 false를 돌려준다. 맨 위 근처에서는 늘 false다.
 * 헤더를 실제로 숨기는 것은 CSS가 하고(SiteHeader.module.css), 모바일 폭에서만 숨긴다.
 */
function useScrollingDown(): boolean {
  const [down, setDown] = useState(false);
  useEffect(() => {
    let lastY = window.scrollY;
    function onScroll() {
      const y = window.scrollY;
      if (Math.abs(y - lastY) < SCROLL_TOLERANCE) return;
      setDown(y > lastY && y > ALWAYS_SHOWN_UNTIL);
      lastY = y;
    }
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, []);
  return down;
}

/**
 * 프로필 동그라미에 넣을 닉네임 첫 글자. slice(0, 1)은 이모지(서로게이트 쌍)를 반쪽만 잘라 깨지므로
 * 글자(코드 포인트) 단위로 자른다. 예: "😀진엽" → "😀"
 */
function firstLetter(nickname: string): string {
  return Array.from(nickname)[0] ?? "";
}

export default function SiteHeader() {
  const pathname = usePathname();
  const loginUnknown = isLoginCheckPath(pathname);
  const checked = useLoginMember(!loginUnknown);
  const member = loginUnknown ? undefined : checked;
  // 훅은 아래 return null보다 먼저 불러야 한다. 관리자·서비스 소개 화면에서는 헤더가 없으므로 연결하지 않는다
  const unread = useUnreadCount(Boolean(member) && !isStandalonePath(pathname));
  const scrollingDown = useScrollingDown();

  if (isStandalonePath(pathname)) {
    return null;
  }

  return (
    <>
      <header className={styles.header} data-hidden={scrollingDown ? "" : undefined}>
        {/* 데스크톱: 로고 + (로그인했으면 알림·닉네임·[관리자면 관리자 페이지]·로그아웃, 아니면 로그인·회원가입) */}
        <div className={`${styles.bar} ${styles.desktop}`}>
          <Link href="/" className={styles.logo}>
            <Logo size={24} priority flow />
          </Link>
          {/* 메뉴는 사이드바(SiteSidebar.tsx)에 있다. 계정 버튼을 오른쪽 끝으로 민다 */}
          <div className={styles.spacer} />
          {/* 확인하는 동안과 로그인 확인 화면에서는 비워 둔다(로그인이 잠깐 보였다가 바뀌지 않게). 자리는 유지한다 */}
          <div className={styles.account} style={{ visibility: member === undefined ? "hidden" : undefined }}>
            {member ? (
              <>
                <NotificationBell unread={unread} />
                <Link href="/mypage" className={styles.member}>
                  <span className="avatar avatar-sm" aria-hidden="true">
                    {firstLetter(member.nickname)}
                  </span>
                  <span className={`truncate ${styles.nickname}`}>{member.nickname}</span>
                </Link>
                {/* 관리자 화면은 로그인 정보로 그리는 동적 화면이라 미리 받아 둘 이득이 없고, prefetch마다 proxy가 권한 확인 요청을 한 번 더 보낸다 */}
                {member.role === "ADMIN" && (
                  <Link href="/admin" prefetch={false} className={`btn btn-ghost btn-sm btn-pill ${styles.accountButton}`}>
                    <Icon name="shield" size={16} />
                    관리자 페이지
                  </Link>
                )}
                <LogoutButton className={styles.accountButton} />
              </>
            ) : (
              <>
                <Link href="/login" className={`btn btn-ghost btn-sm btn-pill ${styles.accountButton}`}>
                  로그인
                </Link>
                <Link href="/signup" className={`btn btn-primary btn-sm btn-pill ${styles.accountButton}`}>
                  회원가입
                </Link>
              </>
            )}
          </div>
        </div>

        {/* 모바일: 왼쪽 홈 버튼(로고 마크) + 오른쪽 로그인(로그인했으면 알림·마이페이지·[관리자면 방패 아이콘]·로그아웃).
            하단 메뉴에는 마이페이지가 없어서, 저장한 콘텐츠·포인트·최근 본 밈은 여기 마이페이지로 들어간다(#270) */}
        <div className={`${styles.bar} ${styles.mobile}`}>
          <Link href="/" aria-label="trendizm 홈" className={styles.mobileHome}>
            <Logo variant="mark" size={24} priority flow />
          </Link>
          {member === undefined ? null : member ? (
            <div className={styles.mobileAccount}>
              <NotificationBell unread={unread} />
              <Link href="/mypage" aria-label="마이페이지" className={styles.mobileMember}>
                <span className="avatar avatar-sm" aria-hidden="true">
                  {firstLetter(member.nickname)}
                </span>
              </Link>
              {member.role === "ADMIN" && (
                <Link href="/admin" prefetch={false} aria-label="관리자 페이지" className="btn btn-ghost btn-icon btn-pill">
                  <Icon name="shield" />
                </Link>
              )}
              <LogoutButton />
            </div>
          ) : (
            <div className={styles.mobileAccount}>
              <Link href="/login" className="btn btn-secondary btn-sm btn-pill">
                로그인
              </Link>
            </div>
          )}
        </div>
      </header>

      {/* 1023px 이하(사이드바가 없는 폭): 화면 하단에 고정한 핵심 메뉴 5개 */}
      <nav aria-label="주요 메뉴" className={styles.bottomNav}>
        <ul className={styles.bottomNavList}>
          {SITE_MENU.map((item) => {
            const selected = isUnder(pathname, item.href);
            return (
              <li key={item.href}>
                <Link href={item.href} aria-current={selected ? "page" : undefined} className={styles.bottomNavLink}>
                  <Icon name={item.icon} size={22} strokeWidth={selected ? 2.1 : 1.75} />
                  {item.short}
                </Link>
              </li>
            );
          })}
        </ul>
      </nav>
    </>
  );
}
